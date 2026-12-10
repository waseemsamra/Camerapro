# ProLens AI / CameraPro

Android prototype for natural portrait photography, local image analysis and optional automatic capture. No cloud upload or cosmetic face filters. Device testing is required. Debug APK for testing only.

## Studio v0.3 (experimental)
Build branch studio-v03 using Codemagic android-debug. APK: ProLensAI-Studio-v0.3.apk. Previous main and ultra-v02 remain unchanged.

Modes: Natural (face guidance and optional single automatic capture), manufacturer Night/HDR/Bokeh/Auto when exposed, high-detail negotiated capture, RAW DNG and Ultra HDR JPEG when supported. Manual ISO/exposure time and white balance are capability-gated Camera2 interop; actual behavior must be tested. EV, flash, torch, zoom, timer, Samsung Camera shortcut. RAW is not Samsung Expert RAW computational RAW. Studio edits JPEG copies offline with 12 looks plus Original, preview and adjustable exposure, tint, detail, noise and saturation. Processed exports are SDR JPEG and may be downsampled to at most 16 MP according to device memory; source remains unchanged. No paid filters or uploads. Device capability report is in Pro controls. No guarantee of 200 MP, physical lens switching or proprietary Samsung modes. Debug signing may differ from previous builds. Test build and device behavior before relying on it.

## Studio v0.4 (experimental)
Branch studio-v04. Adds Adaptive Natural offline look (bounded neutral-sample white balance and exposure adjustment), optional automatic enhanced JPEG copy, bidirectional tint, grid, negotiated megapixel display, manual lens focus where available, and edited export cap of 24 MP subject to heap memory. Originals retained. RAW and Ultra HDR originals are not auto-enhanced. Not tested on a physical phone; Samsung proprietary modes remain device-dependent. Debug APK signatures may differ. Use the versioned build artifact.
