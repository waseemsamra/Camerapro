"""Opt-in, authenticated Kling video wardrobe API. Never expose the fal key to Android."""
import base64
import binascii
import json
import math
import os
import re
import subprocess
import tempfile
import threading
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid

import wardrobe_api as wardrobe
from wardrobe_api import Problem

MODEL = "kling/v4/video-to-video/edit"
QUEUE = "https://queue.fal.run/kling/v4"
MAX_VIDEO = 90 * 1024 * 1024
MAX_JSON = 8192
MAX_MS = 30000
MAX_INFLIGHT = threading.BoundedSemaphore(2)

class _NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *args, **kwargs):
        return None

PROVIDER_OPENER=urllib.request.build_opener(_NoRedirect())
SCENES = {
    "original": "Keep the exact original background, props, lighting and camera framing.",
    "luxury_cafe": "Change only the environment to a refined luxury cafe, maintaining the original camera angles, seat and all subject motion.",
    "executive": "Change the environment to a tasteful modern executive lounge; keep the subject's posture, motion and camera perspective.",
    "rooftop": "Change the environment to an elegant city rooftop at golden hour, retaining the subject's original motion and camera perspective.",
}
SMART_TEMPLATES = {
    "royal-reveal": {
        "name": "Royal Reveal",
        "scene": "executive",
        "outfit": "Tailored black-and-gold evening wear, elegant understated jewelry",
        "background": "An opulent warm chandelier hotel ballroom with dark marble and gold details",
        "instruction": "Change the background to an elegant grand hotel ballroom, warm chandelier lighting and tasteful gold marble architecture."
    },
    "runway-editorial": {
        "name": "Runway Editorial",
        "scene": "executive",
        "outfit": "Sophisticated neutral high-fashion tailored outfit",
        "background": "A refined minimalist editorial fashion studio with neutral set and soft studio lights",
        "instruction": "Replace the background with a modern minimalist beige editorial fashion studio, architectural panels and soft sculpted lighting."
    },
    "pearl-beauty": {
        "name": "Pearl Beauty",
        "scene": "executive",
        "outfit": "Refined pearl ivory or blush satin clothing, naturally styled",
        "background": "A luminous luxury beauty studio with rose tones, pearl accents and soft daylight",
        "instruction": "Replace the environment with a premium beauty studio, ivory and muted blush pink materials, diffused soft daylight and subtle pearl-inspired accents. Preserve all cosmetic bottles, packaging, product labels, hands and demonstrations."
    },
    "city-rush": {
        "name": "City Rush",
        "scene": "rooftop",
        "outfit": "Contemporary streetwear, sleek dark layers and subtle teal detail",
        "background": "A modern city street at blue hour with cyan and warm amber lighting",
        "instruction": "Transform the environment into a contemporary city street at blue hour with teal and amber practical lights, keeping camera movement and geometry consistent."
    },
    "horizon-stories": {
        "name": "Horizon Stories",
        "scene": "rooftop",
        "outfit": "Elegant breathable travel wear in warm sand and linen tones",
        "background": "A scenic desert mountain overlook at golden hour",
        "instruction": "Replace the backdrop with a scenic desert mountain overlook at golden hour, atmospheric layered scenery and realistic outdoor light; keep the same subject position, surfaces and movement needed for the original action."
    },
    "signature-product": {
        "name": "Signature Product",
        "scene": "executive",
        "outfit": "Polished neutral brand-presenter attire with understated premium styling",
        "background": "A high-end product studio with warm stone, dramatic diffused light and clean surfaces",
        "instruction": "Transform the environment into a premium product presentation studio with warm neutral stone and soft directional lighting. Preserve every original product, original brand packaging, label legibility, size, placement, hand interaction and action sequence; do not invent product details."
    },
    "cafe-moments": {
        "name": "Café Moments",
        "scene": "luxury_cafe",
        "outfit": "Warm cream and caramel casual-chic outfit",
        "background": "A cozy luxury café with soft window daylight and warm décor",
        "instruction": "Replace the environment with a cozy upscale cafe with warm timber, cream decor and daylight. Preserve the original food, drinks, table interactions and movements."
    },
    "property-reveal": {
        "name": "Property Reveal",
        "scene": "executive",
        "outfit": "Premium professional tailored attire in neutral tones",
        "background": "An elegant modern luxury interior with architectural glass and neutral finishes",
        "instruction": "If the input is a fictional or staged presenter clip, transform the environment into an elegant contemporary interior set. Preserve all actual property details if the source depicts a real listed property; do not misrepresent a real property. Keep original physical layout and subject motion."
    },
    "creator-pulse": {
        "name": "Creator Pulse",
        "scene": "rooftop",
        "outfit": "Bold modern creator streetwear with playful lavender and teal accents",
        "background": "A vibrant contemporary creator studio or urban rooftop with colorful accent lighting",
        "instruction": "Transform background to a tasteful contemporary creator studio with vibrant lavender and teal accent lights, preserving subject motion and original interaction surfaces."
    },
    "minimal-story": {
        "name": "Minimal Story",
        "scene": "luxury_cafe",
        "outfit": "Clean minimal neutral everyday outfit in ivory and soft linen",
        "background": "A calm sunlit minimal lifestyle interior with cream linen and greenery",
        "instruction": "Replace the background with a calm sunlit minimalist lifestyle interior, cream linen, pale wood and greenery with gentle natural lighting."
    },
    "velvet-gala": {
        "name": "Velvet Gala",
        "scene": "executive",
        "outfit": "Burgundy velvet evening jacket or gown with fine gold accessories",
        "background": "Grand theatre foyer with crimson velvet drapes and warm chandeliers",
        "instruction": "Restyle the suitable environment to Grand theatre foyer with crimson velvet drapes and warm chandeliers. Keep lighting realistic, stable across frames and consistent with original camera movement and action surfaces."
    },
    "paris-chic": {
        "name": "Paris Chic",
        "scene": "executive",
        "outfit": "Cream tweed jacket with charcoal tailored separates and discreet accessories",
        "background": "A bright Parisian atelier with ornate mouldings and cool daylight",
        "instruction": "Restyle the suitable environment to A bright Parisian atelier with ornate mouldings and cool daylight. Keep lighting realistic, stable across frames and consistent with original camera movement and action surfaces."
    },
    "rose-quartz": {
        "name": "Rose Quartz",
        "scene": "executive",
        "outfit": "Dusty rose silk blouse or tailored rose silk top with delicate jewelry",
        "background": "Rose-pink marble beauty studio with frosted glass and a floral accent",
        "instruction": "Restyle the suitable environment to Rose-pink marble beauty studio with frosted glass and a floral accent. Keep lighting realistic, stable across frames and consistent with original camera movement and action surfaces. Preserve original cosmetics, skin texture, product labels and demonstration details."
    },
    "urban-denim": {
        "name": "Urban Denim",
        "scene": "rooftop",
        "outfit": "Indigo denim jacket layered over a crisp white top with dark jeans",
        "background": "An urban arts district with painted brick and warm street lamps",
        "instruction": "Restyle the suitable environment to An urban arts district with painted brick and warm street lamps. Keep lighting realistic, stable across frames and consistent with original camera movement and action surfaces."
    },
    "coastal-escape": {
        "name": "Coastal Escape",
        "scene": "rooftop",
        "outfit": "Sky-blue linen resort set with light woven accessories",
        "background": "Sunlit Mediterranean coastal terrace overlooking turquoise sea",
        "instruction": "Restyle the suitable environment to Sunlit Mediterranean coastal terrace overlooking turquoise sea. Keep lighting realistic, stable across frames and consistent with original camera movement and action surfaces."
    },
    "clean-tech": {
        "name": "Clean Tech",
        "scene": "executive",
        "outfit": "Slate-gray technical overshirt with minimal black detailing",
        "background": "A sleek technology demo studio with matte graphite surfaces and blue light accents",
        "instruction": "Restyle the suitable environment to A sleek technology demo studio with matte graphite surfaces and blue light accents. Keep lighting realistic, stable across frames and consistent with original camera movement and action surfaces. Preserve all original product dimensions, brand packaging, readable labels, hand interactions and demonstrations."
    },
    "garden-brunch": {
        "name": "Garden Brunch",
        "scene": "luxury_cafe",
        "outfit": "Pastel green cotton outfit with subtle botanical detailing",
        "background": "A sunlit garden restaurant with flowers, glass and lush foliage",
        "instruction": "Restyle the suitable environment to A sunlit garden restaurant with flowers, glass and lush foliage. Keep lighting realistic, stable across frames and consistent with original camera movement and action surfaces. Preserve original food, beverages, serving objects and interactions."
    },
    "glass-penthouse": {
        "name": "Glass Penthouse",
        "scene": "executive",
        "outfit": "Sleek navy tailored suit or coordinated blazer outfit",
        "background": "An elegant fictional high-rise penthouse studio set with floor-to-ceiling glass and city views",
        "instruction": "Restyle the suitable environment to An elegant fictional high-rise penthouse studio set with floor-to-ceiling glass and city views. Keep lighting realistic, stable across frames and consistent with original camera movement and action surfaces. Use a fictional or staged presenter set only; if the source depicts a real property, preserve its actual architectural details and layout rather than misrepresenting the listing."
    },
    "pop-studio": {
        "name": "Pop Studio",
        "scene": "rooftop",
        "outfit": "Color-block coral and cobalt bomber or coordinated fashion jacket",
        "background": "A modern pop-art creator studio with geometric colored panels",
        "instruction": "Restyle the suitable environment to A modern pop-art creator studio with geometric colored panels. Keep lighting realistic, stable across frames and consistent with original camera movement and action surfaces."
    },
    "morning-linen": {
        "name": "Morning Linen",
        "scene": "luxury_cafe",
        "outfit": "Soft oatmeal linen shirt with relaxed neutral trousers",
        "background": "A cozy morning apartment with warm light, airy curtains and pale wood",
        "instruction": "Restyle the suitable environment to A cozy morning apartment with warm light, airy curtains and pale wood. Keep lighting realistic, stable across frames and consistent with original camera movement and action surfaces."
    },
    "midnight-luxe": {
        "name": "Midnight Luxe",
        "scene": "executive",
        "outfit": "Midnight navy satin tuxedo or evening ensemble with silver accessories",
        "background": "An upscale rooftop lounge with blue velvet, silver light and city bokeh",
        "instruction": "Restyle the suitable environment to An upscale rooftop lounge with blue velvet, silver light and city bokeh. Keep lighting realistic, stable across frames and consistent with original camera movement and action surfaces."
    },
    "monochrome-muse": {
        "name": "Monochrome Muse",
        "scene": "executive",
        "outfit": "Sculptural black-and-white high-fashion tailoring with clean silhouettes",
        "background": "A monochrome photography studio with dramatic architectural shadows",
        "instruction": "Restyle the suitable environment to A monochrome photography studio with dramatic architectural shadows. Keep lighting realistic, stable across frames and consistent with original camera movement and action surfaces."
    },
    "golden-glow": {
        "name": "Golden Glow",
        "scene": "executive",
        "outfit": "Champagne silk top with subtle gold-thread accents",
        "background": "A warm honey-toned skincare studio with golden backlight and neutral travertine",
        "instruction": "Restyle the suitable environment to A warm honey-toned skincare studio with golden backlight and neutral travertine. Keep lighting realistic, stable across frames and consistent with original camera movement and action surfaces. Preserve original cosmetics, skin texture, product labels and demonstration details."
    },
    "retro-weekend": {
        "name": "Retro Weekend",
        "scene": "rooftop",
        "outfit": "Vintage mustard knit polo or sweater with wide-leg brown trousers",
        "background": "A stylish 1970s-inspired living room with earthy upholstery and analog details",
        "instruction": "Restyle the suitable environment to A stylish 1970s-inspired living room with earthy upholstery and analog details. Keep lighting realistic, stable across frames and consistent with original camera movement and action surfaces."
    },
    "alpine-retreat": {
        "name": "Alpine Retreat",
        "scene": "rooftop",
        "outfit": "Forest-green insulated outdoor jacket with cream knit layers",
        "background": "A mountain lodge terrace overlooking snow-dusted alpine peaks",
        "instruction": "Restyle the suitable environment to A mountain lodge terrace overlooking snow-dusted alpine peaks. Keep lighting realistic, stable across frames and consistent with original camera movement and action surfaces."
    },
    "artisan-story": {
        "name": "Artisan Story",
        "scene": "executive",
        "outfit": "Olive cotton workwear overshirt with textured natural apron where appropriate",
        "background": "An artisan studio with wood benches, craft tools and warm ambient light",
        "instruction": "Restyle the suitable environment to An artisan studio with wood benches, craft tools and warm ambient light. Keep lighting realistic, stable across frames and consistent with original camera movement and action surfaces. Preserve all original product dimensions, brand packaging, readable labels, hand interactions and demonstrations."
    },
    "noir-dining": {
        "name": "Noir Dining",
        "scene": "luxury_cafe",
        "outfit": "Deep plum formal dinner outfit with refined accessories",
        "background": "A candlelit fine dining restaurant with dark wood and intimate lighting",
        "instruction": "Restyle the suitable environment to A candlelit fine dining restaurant with dark wood and intimate lighting. Keep lighting realistic, stable across frames and consistent with original camera movement and action surfaces. Preserve original food, beverages, serving objects and interactions."
    },
    "marble-residence": {
        "name": "Marble Residence",
        "scene": "executive",
        "outfit": "Camel double-breasted blazer or tailored camel ensemble",
        "background": "A fictional elegant residence showroom with white marble and warm bronze accents",
        "instruction": "Restyle the suitable environment to A fictional elegant residence showroom with white marble and warm bronze accents. Keep lighting realistic, stable across frames and consistent with original camera movement and action surfaces. Use a fictional or staged presenter set only; if the source depicts a real property, preserve its actual architectural details and layout rather than misrepresenting the listing."
    },
    "neon-night": {
        "name": "Neon Night",
        "scene": "rooftop",
        "outfit": "Electric violet streetwear with reflective silver detailing",
        "background": "A futuristic neon creator set with magenta and blue practical lights",
        "instruction": "Restyle the suitable environment to A futuristic neon creator set with magenta and blue practical lights. Keep lighting realistic, stable across frames and consistent with original camera movement and action surfaces."
    },
    "rainy-day": {
        "name": "Rainy Day",
        "scene": "luxury_cafe",
        "outfit": "Heather-gray cable-knit sweater with a dark wool scarf",
        "background": "A peaceful interior next to a rain-streaked window and soft muted light",
        "instruction": "Restyle the suitable environment to A peaceful interior next to a rain-streaked window and soft muted light. Keep lighting realistic, stable across frames and consistent with original camera movement and action surfaces."
    },
    "emerald-palace": {
        "name": "Emerald Palace",
        "scene": "executive",
        "outfit": "Emerald velvet formal ensemble with understated antique gold trim",
        "background": "A grand art deco salon with emerald stone accents and brass fixtures",
        "instruction": "Restyle the suitable environment to A grand art deco salon with emerald stone accents and brass fixtures. Keep lighting realistic, stable across frames and consistent with original camera movement and action surfaces."
    },
    "desert-couture": {
        "name": "Desert Couture",
        "scene": "executive",
        "outfit": "Flowing sand-colored couture outfit with sculptural layered fabric",
        "background": "A minimalist desert fashion set with sculpted dunes and sculptural sandstone",
        "instruction": "Restyle the suitable environment to A minimalist desert fashion set with sculpted dunes and sculptural sandstone. Keep lighting realistic, stable across frames and consistent with original camera movement and action surfaces."
    },
    "botanical-spa": {
        "name": "Botanical Spa",
        "scene": "executive",
        "outfit": "Sage-green wrap-style cotton or linen outfit with natural texture",
        "background": "A serene spa studio with bamboo, green leaves and soft stone",
        "instruction": "Restyle the suitable environment to A serene spa studio with bamboo, green leaves and soft stone. Keep lighting realistic, stable across frames and consistent with original camera movement and action surfaces. Preserve original cosmetics, skin texture, product labels and demonstration details."
    },
    "sport-luxe": {
        "name": "Sport Luxe",
        "scene": "rooftop",
        "outfit": "Graphite athletic zip jacket with white piping and coordinated joggers",
        "background": "A clean premium fitness studio with expansive glass and soft daylight",
        "instruction": "Restyle the suitable environment to A clean premium fitness studio with expansive glass and soft daylight. Keep lighting realistic, stable across frames and consistent with original camera movement and action surfaces."
    },
    "tropical-retreat": {
        "name": "Tropical Retreat",
        "scene": "rooftop",
        "outfit": "Teal and tropical-print resort wear with a modest lightweight layer",
        "background": "A lush tropical resort terrace with palms and bright filtered daylight",
        "instruction": "Restyle the suitable environment to A lush tropical resort terrace with palms and bright filtered daylight. Keep lighting realistic, stable across frames and consistent with original camera movement and action surfaces."
    },
    "studio-unbox": {
        "name": "Studio Unbox",
        "scene": "executive",
        "outfit": "Crisp cobalt button-down or smart cobalt top with clean tailored fit",
        "background": "A bright modern unboxing studio with a simple neutral presentation table",
        "instruction": "Restyle the suitable environment to A bright modern unboxing studio with a simple neutral presentation table. Keep lighting realistic, stable across frames and consistent with original camera movement and action surfaces. Preserve all original product dimensions, brand packaging, readable labels, hand interactions and demonstrations."
    },
    "tea-lounge": {
        "name": "Tea Lounge",
        "scene": "luxury_cafe",
        "outfit": "Dusty lavender silk or crisp fine-knit outfit with subtle accessories",
        "background": "A softly lit luxury tea lounge with floral porcelain decor and pastel upholstery",
        "instruction": "Restyle the suitable environment to A softly lit luxury tea lounge with floral porcelain decor and pastel upholstery. Keep lighting realistic, stable across frames and consistent with original camera movement and action surfaces. Preserve original food, beverages, serving objects and interactions."
    },
    "urban-loft": {
        "name": "Urban Loft",
        "scene": "executive",
        "outfit": "Charcoal relaxed-cut blazer with polished dark separates",
        "background": "A fictional industrial loft presentation set with exposed brick, glass and modern furniture",
        "instruction": "Restyle the suitable environment to A fictional industrial loft presentation set with exposed brick, glass and modern furniture. Keep lighting realistic, stable across frames and consistent with original camera movement and action surfaces. Use a fictional or staged presenter set only; if the source depicts a real property, preserve its actual architectural details and layout rather than misrepresenting the listing."
    },
    "cherry-pop": {
        "name": "Cherry Pop",
        "scene": "rooftop",
        "outfit": "Cherry-red varsity jacket with cream contrast trim",
        "background": "A playful contemporary creator set with red and cream graphic accents",
        "instruction": "Restyle the suitable environment to A playful contemporary creator set with red and cream graphic accents. Keep lighting realistic, stable across frames and consistent with original camera movement and action surfaces."
    },
    "bookish-hours": {
        "name": "Bookish Hours",
        "scene": "luxury_cafe",
        "outfit": "Chestnut corduroy jacket over ivory knitwear",
        "background": "A cozy library reading nook with warm shelves and a vintage lamp",
        "instruction": "Restyle the suitable environment to A cozy library reading nook with warm shelves and a vintage lamp. Keep lighting realistic, stable across frames and consistent with original camera movement and action surfaces."
    },
    "starlight-affair": {
        "name": "Starlight Affair",
        "scene": "executive",
        "outfit": "Silver-gray sequined or metallic-textured formal outfit with a refined cut",
        "background": "A glamorous celestial-inspired ballroom with soft starlike practical lights",
        "instruction": "Restyle the suitable environment to A glamorous celestial-inspired ballroom with soft starlike practical lights. Keep lighting realistic, stable across frames and consistent with original camera movement and action surfaces."
    },
    "tokyo-tailored": {
        "name": "Tokyo Tailored",
        "scene": "executive",
        "outfit": "Structured charcoal and moss-green layered Japanese-inspired contemporary tailoring",
        "background": "A minimalist modern Japanese-style gallery with wood screens and concrete",
        "instruction": "Restyle the suitable environment to A minimalist modern Japanese-style gallery with wood screens and concrete. Keep lighting realistic, stable across frames and consistent with original camera movement and action surfaces."
    },
    "ice-crystal": {
        "name": "Ice Crystal",
        "scene": "executive",
        "outfit": "Ice-blue satin or polished pale blue tailored top with crystal-like jewelry",
        "background": "A pristine cool-toned beauty set with frosted glass and soft silver light",
        "instruction": "Restyle the suitable environment to A pristine cool-toned beauty set with frosted glass and soft silver light. Keep lighting realistic, stable across frames and consistent with original camera movement and action surfaces. Preserve original cosmetics, skin texture, product labels and demonstration details."
    },
    "sandstone-street": {
        "name": "Sandstone Street",
        "scene": "rooftop",
        "outfit": "Terracotta utility jacket with beige relaxed trousers",
        "background": "A contemporary warm-toned market street with sandstone facades",
        "instruction": "Restyle the suitable environment to A contemporary warm-toned market street with sandstone facades. Keep lighting realistic, stable across frames and consistent with original camera movement and action surfaces."
    },
    "city-postcard": {
        "name": "City Postcard",
        "scene": "rooftop",
        "outfit": "Smart burgundy travel coat layered over cream basics",
        "background": "An elegant European-inspired boulevard with historic architecture and soft afternoon light",
        "instruction": "Restyle the suitable environment to An elegant European-inspired boulevard with historic architecture and soft afternoon light. Keep lighting realistic, stable across frames and consistent with original camera movement and action surfaces."
    },
    "black-label": {
        "name": "Black Label",
        "scene": "executive",
        "outfit": "Charcoal mock-neck top with a sharp black tailored jacket",
        "background": "A dark premium product studio with a black stone display surface and controlled edge lighting",
        "instruction": "Restyle the suitable environment to A dark premium product studio with a black stone display surface and controlled edge lighting. Keep lighting realistic, stable across frames and consistent with original camera movement and action surfaces. Preserve all original product dimensions, brand packaging, readable labels, hand interactions and demonstrations."
    },
    "sunset-terrace": {
        "name": "Sunset Terrace",
        "scene": "luxury_cafe",
        "outfit": "Coral linen dinner outfit with subtle woven details",
        "background": "A luxury outdoor restaurant terrace with warm sunset light and a leafy skyline",
        "instruction": "Restyle the suitable environment to A luxury outdoor restaurant terrace with warm sunset light and a leafy skyline. Keep lighting realistic, stable across frames and consistent with original camera movement and action surfaces. Preserve original food, beverages, serving objects and interactions."
    },
    "garden-villa": {
        "name": "Garden Villa",
        "scene": "executive",
        "outfit": "Cream tailored blazer and light olive coordinated outfit",
        "background": "A fictional villa showcase set with airy living room, garden-facing glass and mature greenery",
        "instruction": "Restyle the suitable environment to A fictional villa showcase set with airy living room, garden-facing glass and mature greenery. Keep lighting realistic, stable across frames and consistent with original camera movement and action surfaces. Use a fictional or staged presenter set only; if the source depicts a real property, preserve its actual architectural details and layout rather than misrepresenting the listing."
    },
    "electric-sport": {
        "name": "Electric Sport",
        "scene": "rooftop",
        "outfit": "Citrus-yellow and black performance windbreaker with coordinated sportswear",
        "background": "A dynamic creator sports set with graphic track lines and bright accent lights",
        "instruction": "Restyle the suitable environment to A dynamic creator sports set with graphic track lines and bright accent lights. Keep lighting realistic, stable across frames and consistent with original camera movement and action surfaces."
    },
    "quiet-evening": {
        "name": "Quiet Evening",
        "scene": "luxury_cafe",
        "outfit": "Deep blue soft cashmere cardigan with a charcoal base",
        "background": "A calm evening interior with a warm floor lamp and blue dusk through the window",
        "instruction": "Restyle the suitable environment to A calm evening interior with a warm floor lamp and blue dusk through the window. Keep lighting realistic, stable across frames and consistent with original camera movement and action surfaces."
    }
}

RATES = {"720p": 188, "1080p": 282}  # estimated provider cost in thousandths of USD / full source second


def config():
    enabled = os.getenv("PROLENS_ENABLE_VIDEO_AI", "false").lower() == "true"
    rates = {}
    try:
        for key in RATES:
            credits = int(os.getenv("PROLENS_VIDEO_CREDITS_PER_SECOND_" + key.upper(), "0"))
            if not 1 <= credits <= 10000:
                raise ValueError()
            rates[key] = credits
    except ValueError:
        rates = {}
    return enabled and bool(os.getenv("FAL_KEY")) and bool(rates), rates


def pilot_allowed(uid):
    """Fail closed: only explicitly configured, authenticated Supabase users can spend fal credits."""
    ids = {value.strip().lower() for value in os.getenv("PROLENS_VIDEO_TEST_USER_IDS", "").split(",") if value.strip()}
    return isinstance(uid, str) and uid.lower() in ids


def require_ready(uid):
    ready, rates = config()
    if not ready or not pilot_allowed(uid):
        raise Problem(503, "AI Video Wardrobe is not activated for your account yet")
    return rates


def job_uuid(value):
    try:
        return str(uuid.UUID(str(value)))
    except (TypeError, ValueError, AttributeError):
        raise Problem(400, "Invalid video job ID")


def settings(data, token, rates):
    ms = data.get("duration_ms")
    resolution = data.get("resolution")
    scene = data.get("scene", "original")
    if type(ms) is not int or not 3000 <= ms <= MAX_MS:
        raise Problem(400, "Choose a complete video from 3 to 30 seconds; no automatic trimming")
    if resolution not in rates or scene not in SCENES:
        raise Problem(400, "Invalid quality or scene preset")
    outfit_id = data.get("outfit_id") or None
    custom = data.get("custom_outfit", "")
    template_id = data.get("template_id")
    template = None
    if template_id is not None:
        if not isinstance(template_id, str) or template_id not in SMART_TEMPLATES:
            raise Problem(400, "Unknown AI smart template")
        if outfit_id or custom or scene != "original":
            raise Problem(400, "AI smart templates use their own clothing and scene presets")
        template = SMART_TEMPLATES[template_id]
        # Existing wallet/job reservation RPC accepts only the established scene buckets.
        # The deterministic template name is persisted as outfit_name; use its exact scene
        # instruction for provider processing rather than the broad compatibility bucket.
        scene = template["scene"]
        custom = template["outfit"]
    if not isinstance(custom, str) or len(custom) > 500:
        raise Problem(400, "Outfit description must be at most 500 characters")
    custom = custom.strip()
    if bool(outfit_id) == bool(custom):
        raise Problem(400, "Choose one wardrobe outfit or enter a custom outfit")
    item = wardrobe.get_item(outfit_id, token) if outfit_id else None
    seconds = math.ceil(ms / 1000)
    return {"duration_ms": ms, "resolution": resolution, "scene": scene,
            "item": item, "custom": custom, "template": template, "template_id": template_id, "credits": seconds * rates[resolution],
            "estimated_provider_usd": round(seconds * RATES[resolution] / 1000, 3)}


def json_body(h):
    length = int(h.headers.get("Content-Length", "0"))
    if not 0 < length <= MAX_JSON:
        raise Problem(413, "Invalid request size")
    obj = json.loads(h.rfile.read(length))
    if not isinstance(obj, dict):
        raise Problem(400, "Invalid JSON")
    return obj


def upload_metadata(h):
    raw = h.headers.get("X-ProLens-Video-Meta", "")
    if not raw or len(raw) > 12000:
        raise Problem(400, "Video request metadata required")
    try:
        obj = json.loads(base64.b64decode(raw, validate=True))
        if not isinstance(obj, dict):
            raise ValueError()
        return obj
    except (ValueError, binascii.Error):
        raise Problem(400, "Invalid video metadata")


def get_job(uid, ident):
    rows = wardrobe.call("/rest/v1/prolens_video_jobs?select=*&user_id=eq."+uid+"&id=eq."+ident, admin=True)
    return rows[0] if rows else None


def patch_job(uid, ident, data, expected=None):
    path = "/rest/v1/prolens_video_jobs?id=eq."+ident+"&user_id=eq."+uid
    if expected:
        path += "&status=eq."+expected
    return wardrobe.call(path, method="PATCH", admin=True, data=data, prefer="return=representation")


def finish(uid, ident, success, url=None):
    wardrobe.call("/rest/v1/rpc/prolens_finish_video", method="POST", admin=True,
                  data={"p_user":uid,"p_job":ident,"p_success":success,"p_url":url})


def provider_budget_limits():
    # Global protective estimated ceilings, not auto-recharge or authorization to spend.
    try:
        day=int(os.getenv("PROLENS_VIDEO_DAILY_BUDGET_MILLI_USD","25000"))
        month=int(os.getenv("PROLENS_VIDEO_MONTHLY_BUDGET_MILLI_USD","250000"))
        if not 0<=day<=100000000 or not 0<=month<=1000000000 or day>month:
            raise ValueError()
        return day,month
    except (TypeError,ValueError):
        # Invalid configuration fails closed.
        return 0,0


def reserve_provider_budget(ident,s):
    day,month=provider_budget_limits()
    amount=math.ceil(s["duration_ms"]/1000)*RATES[s["resolution"]]
    if amount>day or amount>month:
        return "blocked"
    return wardrobe.call("/rest/v1/rpc/prolens_reserve_provider_video_budget",method="POST",admin=True,
        data={"p_job":ident,"p_cost_milli":amount,"p_day_limit_milli":day,"p_month_limit_milli":month})


def release_provider_budget(ident):
    try:
        wardrobe.call("/rest/v1/rpc/prolens_release_provider_video_budget",method="POST",admin=True,data={"p_job":ident})
    except Exception:
        # Fail safe: if release fails, keep the estimate reserved. No duplicate provider call.
        print(json.dumps({"event":"video_budget_release_deferred"}),flush=True)


def safe_result_url(value):
    if not isinstance(value, str) or len(value) > 3000:
        raise ValueError("invalid output URL")
    p = urllib.parse.urlsplit(value)
    if p.scheme != "https" or not p.hostname or not p.hostname.endswith(".fal.media") or p.username or p.password or p.port not in (None,443):
        raise ValueError("invalid output URL")
    return value


def response(row):
    name=row.get("outfit_name","Video outfit")
    template_id=next((ident for ident,preset in SMART_TEMPLATES.items() if name=="AI template: "+preset["name"]),None)
    return {"id":row["id"],"template_id":template_id,"status":row["status"],"credits":row["credits"],
            "duration_ms":row["duration_ms"],"resolution":row["resolution"],
            "outfit_name":row.get("outfit_name","Video outfit"),"created_at":row.get("created_at"),
            "video_url":row.get("result_url") if row["status"] == "completed" else None,
            "message":"Submission needs review; do not submit another job for this video." if row["status"] in ("submitting","submission_unknown") else None}


def provider_request(path, payload=None):
    # No user-supplied URL, API key or queue endpoint is accepted.
    req = urllib.request.Request(path, data=json.dumps(payload).encode() if payload is not None else None,
        headers={"Authorization":"Key "+os.environ["FAL_KEY"],"Content-Type":"application/json",
                 "X-Fal-Object-Lifecycle-Preference":json.dumps({"expiration_duration_seconds":86400})},
        method="POST" if payload is not None else "GET")
    with PROVIDER_OPENER.open(req, timeout=30) as r:
        raw = r.read(1024*1024+1)
    if len(raw)>1024*1024:
        raise ValueError("oversize provider response")
    return json.loads(raw)


def provider_id(value):
    if not isinstance(value,str) or not re.fullmatch(r"[A-Za-z0-9-]{10,100}",value):
        raise ValueError("invalid provider request ID")
    return value


def probe(path):
    try:
        out = subprocess.run(["ffprobe","-v","error","-show_entries","format=duration,format_name:stream=codec_type,width,height,avg_frame_rate","-of","json",path],capture_output=True,check=True,timeout=15)
        info = json.loads(out.stdout)
        if "mp4" not in info["format"]["format_name"]:
            raise ValueError()
        duration = round(float(info["format"]["duration"])*1000)
        video = next(s for s in info["streams"] if s["codec_type"]=="video")
        w,h = int(video["width"]),int(video["height"])
        a,b = map(int,video["avg_frame_rate"].split("/"))
        if not 3000 <= duration <= MAX_MS+50 or not (700<=w<=4553 and 700<=h<=4553) or not 0.4<=w/h<=2.5 or not 23.9<=a/b<=60.05:
            raise ValueError()
        return min(duration,MAX_MS)
    except (ValueError, KeyError, TypeError, StopIteration, ZeroDivisionError, OSError, subprocess.SubprocessError):
        raise Problem(400,"Invalid video: use MP4, 3–30 seconds, 24–60 fps, minimum 700 pixels per side")


def prompt_for(s):
    if s["item"]:
        outfit = "Replace only the visible clothing with the actual garment in @Image1: match its cut, colors, fabric and pattern. Do not copy a person from the clothing reference."
    else:
        outfit = "Replace the subject's visible clothing with this outfit description: " + s["custom"]
    template=s.get("template")
    if template:
        # Never use the sample model as a character reference. Edit the original person, not their identity.
        outfit = "Restyle visible clothing in this style, adapting the cut naturally to the original person and maintaining appropriate coverage: " + template["outfit"] + ". Do not change exposed skin or body shape. "
        scene=template["instruction"]
        preservation=" Preserve all original foreground products, packaging, readable logos and text, hands, tools and object interactions. If no person is visible, do not invent one; transform only suitable background elements. "
    else:
        scene=SCENES[s["scene"]]
        preservation=""
    return ("Edit @Video1 as a realistic wardrobe and environment change. " + outfit + " " + scene + preservation +
        " Preserve the person's recognizable identity, natural complexion, age, facial geometry, body proportions, expression, lip movements, hands, posture, exact action timing and original voice. Do not change face, add people, text or music. Keep the same video duration and camera motion. Clothing must remain consistent across frames with natural folds and realistic lighting.")


def start(h, token, uid, rates):
    data = upload_metadata(h)
    ident = job_uuid(data.get("job_id"))
    old = get_job(uid, ident)
    if old:
        # No paid retry after an uncertain or lost network response.
        return response(old)
    if data.get("rights_confirmed") is not True:
        raise Problem(400,"Permission to send video and references to fal is required")
    s = settings(data,token,rates)
    if type(data.get("credits")) is not int or data["credits"] != s["credits"]:
        raise Problem(409,"Credit quote changed; refresh before generating")
    length = int(h.headers.get("Content-Length","0"))
    if not 0<length<=MAX_VIDEO or h.headers.get("Content-Type","").split(";")[0]!="video/mp4":
        raise Problem(413,"Video upload must be MP4 and under 90 MB; compress without trimming")
    if not MAX_INFLIGHT.acquire(blocking=False):
        raise Problem(429,"Video processing is busy; try again later")
    temp = None
    try:
        fd,temp=tempfile.mkstemp(suffix=".mp4",prefix="prolens-")
        with os.fdopen(fd,"wb") as out:
            remaining=length
            while remaining:
                chunk=h.rfile.read(min(1024*1024,remaining))
                if not chunk:
                    raise Problem(400,"Video upload interrupted")
                out.write(chunk); remaining-=len(chunk)
        actual=probe(temp)
        if abs(actual-s["duration_ms"])>250 or math.ceil(actual/1000)>math.ceil(s["duration_ms"]/1000):
            raise Problem(409,"Video duration differs from the quote; refresh before generating")
        garment = None
        if s["item"]:
            garment=wardrobe.call("/storage/v1/object/authenticated/"+wardrobe.BUCKET+"/"+s["item"]["image_path"],token,binary=True)
            if not garment.startswith(b"\xff\xd8\xff") or len(garment)>wardrobe.MAX_IMAGE:
                raise Problem(400,"Invalid garment reference")
        reserved=wardrobe.call("/rest/v1/rpc/prolens_reserve_video",method="POST",admin=True,data={
            "p_user":uid,"p_job":ident,"p_outfit":s["item"]["id"] if s["item"] else None,
            "p_name":("AI template: "+s["template"]["name"]) if s.get("template") else s["item"]["name"] if s["item"] else "Custom video outfit","p_cost":s["credits"],
            "p_ms":s["duration_ms"],"p_resolution":s["resolution"],"p_scene":s["scene"]})
        if reserved == "existing":
            return response(get_job(uid,ident))
        if reserved != "reserved":
            raise Problem(402,"Active membership, outfit license and sufficient credits are required")
        # Reserve an estimated provider spend globally before any provider upload or inference.
        # The database transaction covers multiple replicas, admin and every pilot account.
        try:
            provider_budget=reserve_provider_budget(ident,s)
        except Exception:
            finish(uid,ident,False)
            raise Problem(503,"AI spending check unavailable; your reserved ProLens credits were returned")
        if provider_budget!="reserved":
            finish(uid,ident,False)
            raise Problem(429,"AI video budget limit reached; no provider charge was started")
        try:
            import fal_client
            video_url=safe_result_url(fal_client.upload_file(temp))
            inputs={"video_url":video_url,"prompt":prompt_for(s),"keep_audio":True,"resolution":s["resolution"],"aspect_ratio":"auto"}
            # Omit duration: the model follows source duration; never truncate or round it down.
            if garment:
                inputs["image_urls"]=[safe_result_url(fal_client.upload(garment,"image/jpeg"))]
        except Exception:
            # Definitely before inference submission, safe to release the budget and refund.
            release_provider_budget(ident)
            finish(uid,ident,False)
            raise Problem(502,"Video upload to AI provider failed; reserved credits refunded")
        try:
            accepted=provider_request("https://queue.fal.run/"+MODEL,inputs)
            request_id=provider_id(accepted["request_id"])
        except urllib.error.HTTPError as exc:
            if exc.code in (400,401,402,403,404,422,429):
                release_provider_budget(ident)
                finish(uid,ident,False)
                print(json.dumps({"event":"video_provider_rejected","http_status":exc.code}),flush=True)
                if exc.code in (401,402,403):
                    raise Problem(503,"AI provider account unavailable; reserved ProLens credits returned. Try later or contact support.")
                raise Problem(502,"AI provider rejected the generation; reserved credits refunded")
            patch_job(uid,ident,{"status":"submission_unknown"},"submitting")
            return response(get_job(uid,ident))
        except Exception:
            patch_job(uid,ident,{"status":"submission_unknown"},"submitting")
            return response(get_job(uid,ident))
        # Persist the provider handle before handing off. No inference resubmission on errors.
        patch_job(uid,ident,{"status":"queued","provider_request_id":request_id},"submitting")
        return response(get_job(uid,ident))
    finally:
        if temp:
            try: os.unlink(temp)
            except OSError: pass
        MAX_INFLIGHT.release()


def refresh(uid,row):
    if row["status"] not in ("queued","processing"):
        return response(row)
    rid=provider_id(row["provider_request_id"])
    url=QUEUE+"/requests/"+rid
    try:
        # Timestamp the attempt so recurring reconciliation remains fair across jobs.
        patch_job(uid,row["id"],{"last_checked_at":time.strftime("%Y-%m-%dT%H:%M:%SZ",time.gmtime())},row["status"])
        status=provider_request(url+"/status").get("status")
        if status in ("IN_QUEUE","IN_PROGRESS"):
            if row["status"]=="queued" and status=="IN_PROGRESS":
                patch_job(uid,row["id"],{"status":"processing"},"queued")
        elif status=="COMPLETED":
            result=provider_request(url)
            video=safe_result_url(result["video"]["url"])
            finish(uid,row["id"],True,video)
        elif status in ("FAILED","CANCELLED"):
            finish(uid,row["id"],False)
        return response(get_job(uid,row["id"]))
    except urllib.error.HTTPError as exc:
        # A completed result with a validation/failure response is definite; a timeout/404 is not.
        if exc.code==422 and 'status' in locals() and status=="COMPLETED":
            finish(uid,row["id"],False)
            return response(get_job(uid,row["id"]))
        raise Problem(502,"AI provider temporarily unavailable; refresh the same job")
    except (urllib.error.URLError,TimeoutError,ValueError,KeyError,TypeError):
        raise Problem(502,"AI provider temporarily unavailable; refresh the same job")


def handle(h):
    path=urllib.parse.urlsplit(h.path)
    if not path.path.startswith("/v1/video/"):
        return False
    try:
        if not wardrobe.URL.startswith("https://") or not wardrobe.ANON or not wardrobe.SERVICE:
            raise Problem(503,"Account service is not configured")
        token,uid=wardrobe.auth(h)
        if path.path=="/v1/video/config" and h.command=="GET":
            ready,rates=config()
            h.reply(200,{"enabled":ready and pilot_allowed(uid),"max_duration_ms":MAX_MS,"model":MODEL,"rates":rates,"scenes":list(SCENES),"smart_templates":[{"id":ident,"name":item["name"],"outfit":item["outfit"],"background":item["background"]} for ident,item in SMART_TEMPLATES.items()] if ready and pilot_allowed(uid) else []})
        elif path.path=="/v1/video/quote" and h.command=="POST":
            s=settings(json_body(h),token,require_ready(uid))
            h.reply(200,{"credits":s["credits"],"duration_ms":s["duration_ms"],"estimated_provider_usd":s["estimated_provider_usd"]})
        elif path.path=="/v1/video/start" and h.command=="POST":
            h.reply(200,start(h,token,uid,require_ready(uid)))
        elif path.path=="/v1/video/status" and h.command=="GET":
            ident=job_uuid(urllib.parse.parse_qs(path.query).get("id",[None])[0]);row=get_job(uid,ident)
            if not row: raise Problem(404,"Video job not found")
            h.reply(200,refresh(uid,row))
        elif path.path=="/v1/video/history" and h.command=="GET":
            rows=wardrobe.call("/rest/v1/prolens_video_jobs?select=*&user_id=eq."+uid+"&order=created_at.desc&limit=30",admin=True)
            h.reply(200,{"jobs":[response(r) for r in rows]})
        else: raise Problem(404,"Video endpoint not found")
    except Problem as e:
        h.reply(e.status,{"error":e.message})
    except (ValueError,KeyError,TypeError,TimeoutError,OSError):
        h.reply(400,{"error":"Invalid video request"})
    return True


def reconciler():
    """Settle persisted jobs even when phone is closed; never start a new inference."""
    while True:
        try:
            if config()[0] and wardrobe.SERVICE:
                rows=wardrobe.call("/rest/v1/prolens_video_jobs?select=*&status=in.(queued,processing)&order=last_checked_at.asc.nullsfirst&limit=12",admin=True)
                for row in rows:
                    try: refresh(row["user_id"],row)
                    except (Problem,ValueError,KeyError,TypeError): pass
        except Exception:
            # Log only generic state; no video links, account IDs, prompts or keys.
            print(json.dumps({"event":"video_reconcile_deferred"}),flush=True)
        time.sleep(30)

def launch_reconciler():
    if config()[0]:
        threading.Thread(target=reconciler,daemon=True,name="prolens-video-reconciler").start()
