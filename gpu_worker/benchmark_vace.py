#!/usr/bin/env python3
"""Offline, bounded Wan2.1 VACE pilot. No API calls, no automatic downloads or GPU rental."""
import argparse
import json
import os
import signal
import subprocess
import sys
import time
from fractions import Fraction
from pathlib import Path
from decimal import Decimal, InvalidOperation

SIZES={(480,832),(832,480),(720,1280),(1280,720)}
def probe(file):
    raw=subprocess.check_output(["ffprobe","-v","error","-select_streams","v:0","-count_frames",
        "-show_entries","stream=width,height,avg_frame_rate,nb_read_frames","-of","json",str(file)],timeout=30)
    s=json.loads(raw)["streams"][0]
    return int(s["width"]),int(s["height"]),Fraction(s["avg_frame_rate"]),int(s["nb_read_frames"])

def validate_media(source,mask,original=None):
    s=probe(source);m=probe(mask)
    if s!=m: raise ValueError("Mask and source must match resolution, frame rate and exact frame count")
    w,h,fps,n=s
    if (w,h) not in SIZES or fps!=16 or not 49<=n<=81 or (n-1)%4:
        raise ValueError("Choose an explicitly prepared 49–81 frame clip at 16 fps, 4n+1 frames, matching 480x832 or 720x1280 (either orientation)")
    if original is not None and probe(original)!=s:
        raise ValueError("Original audio/source clip must have identical video dimensions, frame count and frame rate")
    return w,h,n

def build_command(repo,ckpt,src,mask,output,prompt,width,height,frames,gpus,seed,steps):
    if (width,height) not in SIZES or not 49<=frames<=81 or (frames-1)%4:
        raise ValueError("Unsupported benchmark dimensions/frames")
    if gpus not in (1,2,4,8) or not 1<=steps<=50 or not 0<=seed<=2147483647:
        raise ValueError("Invalid bounded benchmark configuration")
    if not prompt.strip() or len(prompt)>2000: raise ValueError("Use a descriptive prompt up to 2000 characters")
    if gpus==1:
        prefix=[sys.executable,str(repo/"generate.py")]
        parallel=["--offload_model","True","--t5_cpu"]
    else:
        prefix=[sys.executable,"-m","torch.distributed.run","--nproc_per_node",str(gpus),str(repo/"generate.py")]
        parallel=["--dit_fsdp","--t5_fsdp","--ulysses_size",str(gpus)]
    return prefix+["--task","vace-14B","--size",f"{width}*{height}","--ckpt_dir",str(ckpt),"--src_video",str(src),"--src_mask",str(mask),
        "--prompt",prompt,"--frame_num",str(frames),"--save_file",str(output),"--base_seed",str(seed),"--sample_steps",str(steps)]+parallel

def bounds(hourly,gpus,minutes):
    rate=Decimal(str(hourly))
    if not rate.is_finite() or rate<=0 or rate>100 or gpus not in (1,2,4,8) or not 1<=minutes<=60:
        raise ValueError("Enter the actual GPU hourly rate and a max runtime of 1–60 minutes")
    return rate*Decimal(gpus)*Decimal(minutes)/Decimal(60)

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("--repo",type=Path,required=True,help="Local verified Wan2.1 source checkout")
    p.add_argument("--checkpoint",type=Path,required=True,help="Local Wan2.1-VACE-14B weights")
    p.add_argument("--source",type=Path,required=True,help="Prepared video, editable regions grey")
    p.add_argument("--mask",type=Path,required=True,help="Matching mask video, white edits and black preserves")
    p.add_argument("--original",type=Path,help="Matching source clip carrying original audio, if desired")
    p.add_argument("--prompt",required=True,help="Describe output appearance and preserved identity")
    p.add_argument("--output",type=Path,required=True,help="New MP4 output; cannot overwrite")
    p.add_argument("--gpus",type=int,choices=[1,2,4,8],default=1)
    p.add_argument("--hourly-usd",required=True,help="Actual per-GPU hourly rental rate")
    p.add_argument("--max-minutes",type=int,default=15)
    p.add_argument("--seed",type=int,default=42);p.add_argument("--steps",type=int,default=30)
    p.add_argument("--execute",action="store_true",help="Run only after manually approving the quoted GPU ceiling and media rights")
    p.add_argument("--confirm-rights",action="store_true")
    args=p.parse_args()
    try:
        paths=[args.repo,args.checkpoint,args.source,args.mask,args.output]
        repo,ckpt,src,mask,out=[x.expanduser().resolve() for x in paths]
        original=args.original.expanduser().resolve() if args.original else None
        if out.suffix.lower()!=".mp4" or out.exists() or out in (src,mask,original):
            raise ValueError("Choose a new output MP4; existing input/output never overwritten")
        if not (repo/"generate.py").is_file() or not ckpt.is_dir():
            raise ValueError("Install a verified pinned model checkout and weights first; no automatic download")
        width,height,frames=validate_media(src,mask,original)
        limit=bounds(args.hourly_usd,args.gpus,args.max_minutes)
        raw=out.with_name(out.stem+".vace_tmp.mp4") if original else out
        if raw.exists():raise ValueError("Temporary output already exists")
        cmd=build_command(repo,ckpt,src,mask,raw,args.prompt,width,height,frames,args.gpus,args.seed,args.steps)
        print(json.dumps({"mode":"execute" if args.execute else "dry_run","gpu_count":args.gpus,"resolution":[width,height],"frames":frames,"max_runtime_minutes":args.max_minutes,"estimated_gpu_compute_ceiling_usd":str(limit.quantize(Decimal("0.001"))),"note":"GPU rental idle time, boot, storage and transfers are not included; stop rented machine manually."}),flush=True)
        if not args.execute:return 0
        if not args.confirm_rights:raise ValueError("Confirm rights to the video and mask before running")
        out.parent.mkdir(parents=True,exist_ok=True)
        start=time.monotonic()
        proc=subprocess.Popen(cmd,cwd=repo,start_new_session=True)
        try:
            status=proc.wait(timeout=args.max_minutes*60)
            if status:raise subprocess.CalledProcessError(status,cmd)
        except (subprocess.TimeoutExpired,KeyboardInterrupt):
            # Stop the full process group, including distributed GPU workers.
            try:os.killpg(proc.pid,signal.SIGKILL)
            except ProcessLookupError:pass
            proc.wait()
            raise
        if not raw.is_file() or raw.stat().st_size<=0:raise ValueError("No video produced")
        if original:
            # Retain source audio if present; no new music or speech. Never replace the original clip.
            subprocess.run(["ffmpeg","-v","error","-n","-i",str(raw),"-i",str(original),"-map","0:v:0","-map","1:a:0?","-c:v","copy","-c:a","aac","-shortest",str(out)],check=True,timeout=120)
            raw.unlink()
        sec=time.monotonic()-start
        cost=Decimal(str(sec))*Decimal(args.hourly_usd)*Decimal(args.gpus)/Decimal(3600)
        print(json.dumps({"output":str(out),"elapsed_seconds":round(sec,2),"estimated_gpu_compute_usd":str(cost.quantize(Decimal("0.001"))),"quality":"unverified; visually compare face, lips, hands, products and clothing consistency"}))
        return 0
    except (OSError,ValueError,KeyError,IndexError,InvalidOperation,subprocess.SubprocessError) as e:
        print("Benchmark stopped: "+str(e),file=sys.stderr);return 1

if __name__=="__main__":sys.exit(main())
