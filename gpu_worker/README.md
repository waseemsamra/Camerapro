# ProLens experimental GPU video edit benchmark

This is a **local, operator-run proof of concept**. It is not connected to the production API, does not rent hardware, does not download any models, and never falls back to FAL. GPU quality, duration, and throughput remain unverified until an authorized test on a GPU. Do not offer this as a production customer feature yet.

- Model candidate: Wan2.1-VACE-14B, Apache-2.0 as documented by the model project. Verify the exact pinned release and weights license before deployment.
- Official sources: https://github.com/Wan-Video/Wan2.1 and https://github.com/ali-vilab/VACE
- VACE expects a mask and a prepared video, where editable regions are gray and white mask areas are regenerated; black mask areas preserve original regions. This benchmark deliberately uses operator-prepared masks; automatic clothing/background tracking is a later step.
- Prepare one explicitly approved 49–81 frame clip at 16 fps (4n+1 frames), 480x832 or 720x1280 or landscape equivalents, and its matching mask. Keep face, original products, hands and text outside the editable region wherever possible. Longer footage will not be silently trimmed by the benchmark.
- Review and pin the upstream code/weights, install its documented CUDA/PyTorch dependencies on the target GPU and obtain consent for the footage. Use a time-bounded rented GPU only after approving the actual rate. Single-GPU feasibility varies with available VRAM; the upstream examples include multi-GPU inference for 14B. Quantized/smaller variants require separate benchmarking.

## Dry-run (no GPU work)

```sh
python gpu_worker/benchmark_vace.py --repo /opt/Wan2.1 --checkpoint /models/Wan2.1-VACE-14B \
  --source /test/prepared.mp4 --mask /test/mask.mp4 --original /test/original.mp4 \
  --prompt "Same presenter and movements, tailored navy blazer and an elegant camera studio, preserve face and hands" \
  --output /test/result.mp4 --gpus 1 --hourly-usd 2.09 --max-minutes 15
```

Replace the hourly rate with the actual quote. Dry-run validates input format and reports a compute ceiling; it does not reserve compute. The quoted cost excludes idle time, model loading before this command, storage, egress and other rental charges. When approved, append `--execute --confirm-rights`. Stop the rental manually after the benchmark. A timed-out local inference is not retried.

## Acceptance criteria

1. Person identity, skin texture, lip motion, hands and any product logos/packaging preserved.
2. Clothing and background consistently transformed on 3–5 second portrait source, original audio intact.
3. Measure elapsed GPU time, memory, failures, and cost (including boot/idle). Compare with the existing FAL result for the same user-approved clip.
4. Test quality with multiple scenes and genders, then decide if longer clips and worker batching are viable.
5. Only then design production GPU queue + authenticated storage + server-owned routing, price quotes, and hard operational limits.

## Production AI budget gate

The existing FAL pilot remains allowlisted and the original engine remains unchanged. The new service-role-only RPC accounts conservatively for estimated video generation cost across every app replica before model submission. Default estimated limits: USD 25 per UTC day and USD 250 per UTC month, configurable on the backend (`PROLENS_VIDEO_DAILY_BUDGET_MILLI_USD`, `PROLENS_VIDEO_MONTHLY_BUDGET_MILLI_USD`, both in USD thousandths). Zero disables new paid video submissions. Failed pre-submission uploads/definite rejections release the budget; accepted or uncertain jobs remain reserved. These are internal estimates, not guaranteed invoice limits, and existing historical charges are not included. Cloud platform billing caps are still recommended.

The admin's ProLens wallet bypass remains intact; provider budget protections apply to everyone. Deployment requires applying `server/sql/prolens_provider_video_budget.sql` to the existing database before starting the updated backend.
