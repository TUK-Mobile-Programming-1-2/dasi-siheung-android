"""Figma reference (360x780dp) vs app capture (1080x2340px @3x): side-by-side, 50% overlay, diff heatmap + score."""
import json, os, sys
from PIL import Image, ImageChops, ImageDraw

REF_DIR, APP_DIR, OUT = sys.argv[1:4]
os.makedirs(OUT, exist_ok=True)
W, H = 360, 780
pairs = {  # app capture -> figma reference
    "auth-role-provider": "figma-auth-role-reference.png",
    "auth": "figma-auth-reference.png",
    "auth-id": "figma-auth-id-reference.png",
    "provider": "figma-provider-reference.png",
    "provider-registration": "figma-provider-registration-reference.png",
    "provider-reg2": "figma-provider-reg2-reference.png",
    "provider-reg3": "figma-provider-reg3-reference.png",
    "provider-reg4": "figma-provider-reg4-reference.png",
    "provider-reg5": "figma-provider-reg5-reference.png",
    "provider-review": "figma-provider-review-reference.png",
}
summary = {}
for app, ref in pairs.items():
    a = Image.open(os.path.join(APP_DIR, app + ".png")).convert("RGB").resize((W, H), Image.LANCZOS)
    r = Image.open(os.path.join(REF_DIR, ref)).convert("RGB").resize((W, H), Image.LANCZOS)
    diff = ImageChops.difference(a, r).convert("L")
    # Heatmap: red where pixels differ by more than a small antialiasing tolerance.
    mask = diff.point(lambda v: 255 if v > 40 else 0)
    heat = Image.blend(r.convert("L").convert("RGB"), Image.new("RGB", (W, H), (255, 255, 255)), 0.6)
    heat.paste((230, 30, 30), mask=mask)
    # Status bar (top 24dp) is system UI, not app layout; exclude from the score.
    body = mask.crop((0, 24, W, H))
    score = sum(1 for v in body.get_flattened_data() if v) / (W * (H - 24))
    summary[app] = {"reference": ref, "diffRatio": round(score, 4)}
    sheet = Image.new("RGB", (W * 4 + 30, H + 24), "white")
    d = ImageDraw.Draw(sheet)
    for i, (img, label) in enumerate([(r, "Figma"), (a, "App"), (Image.blend(r, a, 0.5), "Overlay 50%"), (heat, f"Diff {score:.1%}")]):
        sheet.paste(img, (i * (W + 10), 24))
        d.text((i * (W + 10) + 4, 6), label, fill="black")
    sheet.save(os.path.join(OUT, app + "-compare.png"))
    print(f"{app:24s} diff {score:.1%}")
json.dump(summary, open(os.path.join(OUT, "diff-summary.json"), "w"), indent=2)
