"""Authenticated ProLens wardrobe API. All Supabase secrets live on Railway."""
import base64, binascii, json, os, re, uuid, urllib.request, urllib.error, urllib.parse

URL=os.getenv("SUPABASE_URL","").rstrip("/")
ANON=os.getenv("SUPABASE_PUBLISHABLE_KEY") or os.getenv("SUPABASE_ANON_KEY","")
SERVICE=os.getenv("SUPABASE_SECRET_KEY") or os.getenv("SUPABASE_SERVICE_ROLE_KEY","")
BUCKET="clothing-library"
CATEGORIES=("Casual","Luxury","Formal","Party wear","Traditional","Abaya","Streetwear","Sportswear","Accessories","Other")
MAX_IMAGE=3*1024*1024
MAX_BODY=9*1024*1024

class Problem(Exception):
    def __init__(self,status,message):
        self.status,self.message=status,message

def call(path, token=None, method="GET", data=None, admin=False, binary=False, prefer=None):
    key=SERVICE if admin else ANON
    headers={"apikey":key}
    if token and not admin:
        headers["Authorization"]="Bearer "+token
    elif not key.startswith("sb_"):
        headers["Authorization"]="Bearer "+key
    if data is not None:
        headers["Content-Type"]="image/jpeg" if isinstance(data,bytes) else "application/json"
    if prefer: headers["Prefer"]=prefer
    payload=data if isinstance(data,bytes) else json.dumps(data).encode() if data is not None else None
    try:
        with urllib.request.urlopen(urllib.request.Request(URL+path,data=payload,headers=headers,method=method),timeout=20) as response:
            result=response.read(12*1024*1024+1)
            if len(result)>12*1024*1024: raise Problem(502,"Cloud response too large")
            return result if binary else json.loads(result) if result else {}
    except urllib.error.HTTPError as ex:
        if ex.code==401: raise Problem(401,"Session expired or credentials invalid")
        if ex.code==403: raise Problem(403,"Access denied")
        if ex.code==429: raise Problem(429,"Too many requests")
        if ex.code==400 and path.startswith("/auth/"): raise Problem(400,"Check your email, password or verification status")
        raise Problem(502,"Cloud database request failed")
    except (urllib.error.URLError,TimeoutError,ValueError):
        raise Problem(502,"Cloud database unavailable")

def jpeg(value):
    if not isinstance(value,str): raise Problem(400,"JPEG image required")
    try: raw=base64.b64decode(value,validate=True)
    except (ValueError,binascii.Error): raise Problem(400,"Invalid image")
    if not 10<=len(raw)<=MAX_IMAGE or not raw.startswith(b"\xff\xd8\xff"): raise Problem(400,"JPEG must be under 3 MB")
    return raw

def signed(path,token):
    result=call("/storage/v1/object/sign/"+BUCKET+"/"+path,token,"POST",{"expiresIn":300})
    link=result.get("signedURL","")
    if not link.startswith("/object/sign/"): raise Problem(502,"Unable to sign image")
    return URL+"/storage/v1"+link


# ImageKit is optional. Supabase remains the authoritative original and access check.
IK_ENDPOINT=os.getenv("IMAGEKIT_URL_ENDPOINT","").rstrip("/")
IK_KEY=os.getenv("IMAGEKIT_PRIVATE_KEY","")
IK_FOLDER=os.getenv("IMAGEKIT_FOLDER","/clothing-library").rstrip("/")
IK_ENABLED=os.getenv("PROLENS_ENABLE_IMAGEKIT","false").lower()=="true"

def ik_configured():
    return bool(IK_KEY and re.fullmatch(r"https://ik\.imagekit\.io/[A-Za-z0-9_-]+",IK_ENDPOINT)
                and re.fullmatch(r"/[A-Za-z0-9_/-]+",IK_FOLDER) and ".." not in IK_FOLDER)

def ik_request(url,method,body=None,content_type=None):
    if not ik_configured(): raise Problem(503,"ImageKit is not configured")
    headers={"Authorization":"Basic "+base64.b64encode((IK_KEY+":").encode()).decode()}
    if content_type: headers["Content-Type"]=content_type
    try:
        with urllib.request.urlopen(urllib.request.Request(url,data=body,headers=headers,method=method),timeout=20) as response:
            raw=response.read(1024*1024+1)
            if len(raw)>1024*1024: raise ValueError()
            return json.loads(raw) if raw else {}
    except urllib.error.HTTPError as e:
        if method=="DELETE" and e.code==404: return {}
        raise Problem(502,"ImageKit request failed")
    except (urllib.error.URLError,TimeoutError,ValueError):
        raise Problem(502,"ImageKit request failed")

def ik_valid_path(path):
    return isinstance(path,str) and path.startswith(IK_FOLDER+"/") and bool(re.fullmatch(r"[A-Za-z0-9_-]+\.jpg",path[len(IK_FOLDER)+1:]))

def ik_delete(file_id):
    if not isinstance(file_id,str) or not re.fullmatch(r"[A-Za-z0-9_-]{1,128}",file_id): raise Problem(502,"Invalid ImageKit file ID")
    ik_request("https://api.imagekit.io/v1/files/"+file_id,"DELETE")

def ik_upload(raw,identifier):
    name=item_id(identifier)+".jpg"
    boundary="prolens-"+uuid.uuid4().hex
    parts=[]
    for k,v in {"fileName":name,"folder":IK_FOLDER,"isPrivateFile":"true","useUniqueFileName":"true","responseFields":"isPrivateFile"}.items():
        parts.append(("--"+boundary+"\r\nContent-Disposition: form-data; name=\""+k+"\"\r\n\r\n"+v+"\r\n").encode())
    parts.extend([("--"+boundary+"\r\nContent-Disposition: form-data; name=\"file\"; filename=\""+name+"\"\r\nContent-Type: image/jpeg\r\n\r\n").encode(),raw,b"\r\n",("--"+boundary+"--\r\n").encode()])
    result=ik_request("https://upload.imagekit.io/api/v1/files","POST",b"".join(parts),"multipart/form-data; boundary="+boundary)
    file_id=result.get("fileId",""); path=result.get("filePath","")
    if not re.fullmatch(r"[A-Za-z0-9_-]{1,128}",file_id): raise Problem(502,"Invalid ImageKit response")
    if result.get("isPrivateFile") is not True or not ik_valid_path(path):
        ik_delete(file_id)
        raise Problem(502,"ImageKit did not confirm a private catalog file")
    return file_id,path

def ik_signed(path):
    import hmac,hashlib,time
    if not ik_configured() or not ik_valid_path(path): raise Problem(503,"Invalid ImageKit configuration")
    relative="tr:w-600,q-80/"+path.lstrip("/")
    expiry=str(int(time.time())+300)
    sig=hmac.new(IK_KEY.encode(),(relative+expiry).encode(),hashlib.sha1).hexdigest()
    return IK_ENDPOINT+"/"+relative+"?ik-t="+expiry+"&ik-s="+sig

def mirror_approved(identifier):
    """Trusted operator CLI only; never exposed as a mobile API endpoint."""
    if not IK_ENABLED or not ik_configured(): raise Problem(503,"ImageKit disabled or not configured")
    identifier=item_id(identifier)
    query="/rest/v1/clothing_library?id=eq."+identifier+"&approved=eq.true&rights_confirmed=eq.true"
    rows=call(query+"&select=id,image_path,imagekit_file_id,imagekit_path",admin=True)
    if not rows: raise Problem(404,"Approved outfit not found")
    row=rows[0]
    if row.get("imagekit_file_id"): return {"mirrored":True,"existing":True}
    raw=call("/storage/v1/object/authenticated/"+BUCKET+"/"+row["image_path"],admin=True,binary=True)
    if not raw.startswith(b"\xff\xd8\xff") or len(raw)>MAX_IMAGE: raise Problem(400,"Invalid garment")
    file_id,path=ik_upload(raw,identifier)
    try:
        updated=call(query+"&imagekit_file_id=is.null",method="PATCH",admin=True,prefer="return=representation",data={"imagekit_file_id":file_id,"imagekit_path":path})
        if not isinstance(updated,list) or len(updated)!=1: raise Problem(409,"Outfit changed during mirroring")
    except Problem:
        # A network timeout can occur after the DB commits. Check before cleanup.
        current=call("/rest/v1/clothing_library?id=eq."+identifier+"&select=imagekit_file_id",admin=True)
        if not current or current[0].get("imagekit_file_id")!=file_id:
            ik_delete(file_id)
            raise
    return {"mirrored":True,"existing":False}

def item_id(value):
    try: return str(uuid.UUID(str(value)))
    except (ValueError,TypeError,AttributeError): raise Problem(400,"Invalid outfit ID")

def get_item(identifier,token):
    rows=call("/rest/v1/clothing_library?select=id,name,category,image_path,owner_id,approved,imagekit_file_id&id=eq."+item_id(identifier),token)
    if not rows: raise Problem(404,"Outfit unavailable")
    return rows[0]

def auth(h):
    header=h.headers.get("Authorization","")
    if not header.startswith("Bearer ") or len(header)>12000: raise Problem(401,"Sign in first")
    token=header[7:]
    user=call("/auth/v1/user",token)
    if not user.get("id"): raise Problem(401,"Sign in first")
    return token,user["id"]

def provider(portrait, garment):
    key=os.getenv("OPENAI_API_KEY","")
    if not key or os.getenv("PROLENS_ENABLE_AI","false").lower()!="true": raise Problem(503,"AI is not enabled")
    fields={"model":os.getenv("PROLENS_IMAGE_MODEL","gpt-image-2.5-sunburst"),"prompt":"Edit image 1, the portrait. Image 2 is clothing reference only. Replace only visible clothing using its exact visible cut, colors, pattern, fabric and detailing. Preserve the identity, face, expression, skin tone, hair, proportions, pose, background and lighting from image 1. Never copy a face or body from image 2. Keep a naturally clothed photographic result. Do not add text or fabricated logos. Keep other people unchanged.","quality":"high","size":"1024x1536","output_format":"jpeg","n":"1"}
    boundary="prolens-"+uuid.uuid4().hex
    parts=[]
    for name,value in fields.items():
        parts.append(("--"+boundary+"\r\n"+'Content-Disposition: form-data; name="'+name+'"\r\n\r\n'+value+"\r\n").encode())
    for name,raw in (("portrait.jpg",portrait),("garment.jpg",garment)):
        parts.extend([("--"+boundary+"\r\n"+'Content-Disposition: form-data; name="image[]"; filename="'+name+'"\r\nContent-Type: image/jpeg\r\n\r\n').encode(),raw,b"\r\n"])
    parts.append(("--"+boundary+"--\r\n").encode())
    request=urllib.request.Request("https://api.openai.com/v1/images/edits",data=b"".join(parts),headers={"Authorization":"Bearer "+key,"Content-Type":"multipart/form-data; boundary="+boundary},method="POST")
    try:
        with urllib.request.urlopen(request,timeout=155) as r: data=r.read(20*1024*1024+1)
        if len(data)>20*1024*1024: raise ValueError()
        result=json.loads(data)["data"][0]["b64_json"]
        if not isinstance(result,str) or len(result)>18*1024*1024: raise ValueError()
        return result
    except (urllib.error.URLError,TimeoutError,ValueError,KeyError,IndexError,TypeError):
        raise Problem(502,"AI generation failed")

def handle(h):
    path=urllib.parse.urlsplit(h.path).path
    if not (path.startswith("/v1/account/") or path.startswith("/v1/wardrobe/")): return False
    if path=="/v1/account/readiness" and h.command=="GET":
        import hmac
        test=os.getenv("PROLENS_TEST_TOKEN","")
        if not test or not hmac.compare_digest(h.headers.get("Authorization",""),"Bearer "+test):
            h.reply(401,{"error":"Unauthorized"}); return True
        configured=bool(URL.startswith("https://") and ANON and SERVICE)
        checks={"configured":configured,"auth":False,"schema":False,"storage":False}
        if configured:
            try:
                call("/auth/v1/health"); checks["auth"]=True
            except Problem: pass
            try:
                for table in ("clothing_library","prolens_wallets","clothing_access","wardrobe_generations"):
                    call("/rest/v1/"+table+"?select=*&limit=0",admin=True)
                checks["schema"]=True
            except Problem: pass
            try:
                call("/storage/v1/bucket/"+BUCKET,admin=True); checks["storage"]=True
            except Problem: pass
        h.reply(200 if all(checks.values()) else 503,checks); return True
    try:
        if not URL.startswith("https://") or not ANON or not SERVICE: raise Problem(503,"Supabase is not configured on Railway")
        data={}
        if h.command=="POST":
            size=int(h.headers.get("Content-Length","0"))
            if not 0<size<=MAX_BODY: raise Problem(413,"Invalid request size")
            data=json.loads(h.rfile.read(size))
            if not isinstance(data,dict): raise Problem(400,"Invalid request")
        if path in ("/v1/account/login","/v1/account/signup","/v1/account/refresh") and h.command=="POST":
            if path.endswith("refresh"):
                result=call("/auth/v1/token?grant_type=refresh_token",method="POST",data={"refresh_token":data.get("refresh_token","")})
            else:
                email=data.get("email",""); password=data.get("password","")
                if not isinstance(email,str) or not isinstance(password,str) or not 1<=len(email)<=254 or not 8<=len(password)<=256: raise Problem(400,"Enter a valid email and password (8+ characters)")
                endpoint="/auth/v1/signup" if path.endswith("signup") else "/auth/v1/token?grant_type=password"
                result=call(endpoint,method="POST",data={"email":email,"password":password})
            return h.reply(200,{"access_token":result.get("access_token",""),"refresh_token":result.get("refresh_token",""),"verification_required":not bool(result.get("access_token"))}) or True
        token,uid=auth(h)
        if path=="/v1/account/logout" and h.command=="POST":
            call("/auth/v1/logout",token,"POST",{})
            return h.reply(200,{"ok":True}) or True
        if path=="/v1/account/summary" and h.command=="GET":
            wallets=call("/rest/v1/prolens_wallets?select=balance",token)
            plans=call("/rest/v1/clothing_access?select=paid_until",token)
            history=call("/rest/v1/wardrobe_generations?select=id,outfit_name,status,credits,created_at&order=created_at.desc&limit=30",token)
            return h.reply(200,{"credits":wallets[0]["balance"] if wallets else 0,"paid_until":plans[0]["paid_until"] if plans else None,"history":history}) or True
        if path=="/v1/wardrobe/list" and h.command=="POST":
            category=data.get("category","All"); shared=data.get("shared",False)
            if category!="All" and category not in CATEGORIES: raise Problem(400,"Invalid category")
            offset=data.get("offset",0)
            if type(offset)!=int or not 0<=offset<=10000: raise Problem(400,"Invalid page")
            query="/rest/v1/clothing_library?select=id,name,category,image_path,owner_id,approved,sharing_requested,imagekit_path&order=created_at.desc&limit=24&offset="+str(offset)
            query+=("&approved=eq.true" if shared is True else "&owner_id=eq."+uid)
            if shared is True:
                plan=call("/rest/v1/clothing_access?select=paid_until&paid_until=gt.now()",token)
                if not plan: raise Problem(403,"An active paid membership is required")
            if category!="All": query+="&category=eq."+urllib.parse.quote(category)
            rows=call(query,token)
            for row in rows:
                original=row.pop("image_path")
                mirror=row.pop("imagekit_path",None)
                if shared is True and row.get("approved") and IK_ENABLED and mirror:
                    try: row["image_url"]=ik_signed(mirror)
                    except Problem: row["image_url"]=signed(original,token)
                else: row["image_url"]=signed(original,token)
            return h.reply(200,{"items":rows,"next_offset":offset+len(rows) if len(rows)==24 else None}) or True
        if path=="/v1/wardrobe/add" and h.command=="POST":
            name=data.get("name",""); cat=data.get("category",""); share=data.get("share") is True
            if not isinstance(name,str) or not 1<=len(name.strip())<=80 or cat not in CATEGORIES: raise Problem(400,"Invalid outfit details")
            if share and data.get("rights_confirmed") is not True: raise Problem(400,"Sharing permission required")
            image=jpeg(data.get("image")); ident=str(uuid.uuid4()); image_path=uid+"/"+ident+".jpg"
            existing=call("/rest/v1/clothing_library?select=id&owner_id=eq."+uid+"&limit=100",token)
            if len(existing)>=100: raise Problem(409,"Private library limit reached")
            call("/storage/v1/object/"+BUCKET+"/"+image_path,method="POST",data=image,admin=True)
            try:
                call("/rest/v1/clothing_library",method="POST",admin=True,data={"id":ident,"owner_id":uid,"name":name.strip(),"category":cat,"image_path":image_path,"sharing_requested":share,"rights_confirmed":share})
            except Problem:
                try: call("/storage/v1/object/"+BUCKET+"/"+image_path,method="DELETE",admin=True)
                except Problem: pass
                raise
            return h.reply(201,{"id":ident,"pending_review":share}) or True
        if path=="/v1/wardrobe/delete" and h.command=="POST":
            item=get_item(data.get("id"),token)
            if item["owner_id"]!=uid: raise Problem(403,"Only the owner may delete an outfit")
            if item.get("imagekit_file_id"): ik_delete(item["imagekit_file_id"])
            call("/rest/v1/clothing_library?id=eq."+item["id"],method="DELETE",admin=True)
            try: call("/storage/v1/object/"+BUCKET+"/"+item["image_path"],method="DELETE",admin=True)
            except Problem: pass
            return h.reply(200,{"ok":True}) or True
        if path=="/v1/wardrobe/try-on" and h.command=="POST":
            portrait=jpeg(data.get("image")); item=get_item(data.get("id"),token)
            cost=int(os.getenv("PROLENS_WARDROBE_CREDITS","20"))
            if not 1<=cost<=100000: raise Problem(503,"Invalid credit configuration")
            if not os.getenv("OPENAI_API_KEY") or os.getenv("PROLENS_ENABLE_AI","false").lower()!="true": raise Problem(503,"AI is not enabled")
            garment=call("/storage/v1/object/authenticated/"+BUCKET+"/"+item["image_path"],token,binary=True)
            generation=str(uuid.uuid4())
            reserved=call("/rest/v1/rpc/prolens_reserve_wardrobe",method="POST",admin=True,data={"p_user":uid,"p_generation":generation,"p_outfit":item["id"],"p_name":item["name"],"p_cost":cost})
            if reserved is not True: raise Problem(402,"Active paid membership and sufficient credits are required")
            try:
                result=provider(portrait,garment)
            except Problem:
                call("/rest/v1/rpc/prolens_finish_wardrobe",method="POST",admin=True,data={"p_generation":generation,"p_success":False})
                raise
            call("/rest/v1/rpc/prolens_finish_wardrobe",method="POST",admin=True,data={"p_generation":generation,"p_success":True})
            return h.reply(200,{"image":result,"generated":True,"generation_id":generation}) or True
        raise Problem(404,"Not found")
    except Problem as e: h.reply(e.status,{"error":e.message})
    except (ValueError,KeyError,TypeError,TimeoutError): h.reply(400,{"error":"Invalid request"})
    return True

if __name__=="__main__":
    import sys
    if len(sys.argv)!=3 or sys.argv[1]!="mirror-approved":
        sys.exit("Usage: python wardrobe_api.py mirror-approved OUTFIT_UUID")
    try: print(json.dumps(mirror_approved(sys.argv[2])))
    except Problem as e: sys.exit(e.message)
