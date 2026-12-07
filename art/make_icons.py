"""art/app_icon_source.png (白背景 + 青い時計) からアプリアイコン一式を生成する。

使い方: python art/make_icons.py   (プロジェクトのルートで実行)
- mipmap-*/ic_launcher_foreground.png : アダプティブアイコンの前景 (透過、108dp)
- mipmap-*/ic_launcher_monochrome.png : Android 13+ のテーマアイコン用 (透過、108dp)
- drawable-*/ic_stat_alarm.png        : 通知のステータスバー用 (白シルエット、24dp)
"""
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT / "art" / "app_icon_source.png"
RES = ROOT / "app" / "src" / "main" / "res"

ICON_COLOR = (11, 101, 237)          # 元画像の青
DENSITIES = {"mdpi": 1.0, "hdpi": 1.5, "xhdpi": 2.0, "xxhdpi": 3.0, "xxxhdpi": 4.0}
FOREGROUND_DP = 108                   # アダプティブアイコンのレイヤーサイズ
FOREGROUND_CONTENT = 0.50             # 内容の長辺をキャンバスの何割にするか (丸型マスクでも脚が欠けないよう 50%)
STATUS_DP = 24
STATUS_CONTENT = 22 / 24


def extract_alpha(src: Image.Image) -> Image.Image:
    """白背景の上の青を、白とのブレンド率からアルファに戻す (縁のアンチエイリアスを保つ)"""
    rgb = src.convert("RGB")
    r, _, _ = rgb.split()
    # 画素 = a*青 + (1-a)*白 → R 成分から a を逆算
    span = 255 - ICON_COLOR[0]
    return r.point(lambda v: max(0, min(255, round((255 - v) * 255 / span))))


def render(alpha: Image.Image, color, size_px: int, content_ratio: float) -> Image.Image:
    bbox = alpha.point(lambda v: 255 if v > 40 else 0).getbbox()
    cropped = alpha.crop(bbox)
    scale = size_px * content_ratio / max(cropped.size)
    w, h = max(1, round(cropped.width * scale)), max(1, round(cropped.height * scale))
    mask = cropped.resize((w, h), Image.LANCZOS)
    layer = Image.new("RGBA", (w, h), color + (255,))
    layer.putalpha(mask)
    canvas = Image.new("RGBA", (size_px, size_px), (0, 0, 0, 0))
    canvas.paste(layer, ((size_px - w) // 2, (size_px - h) // 2), layer)
    return canvas


def main():
    alpha = extract_alpha(Image.open(SRC))
    for name, scale in DENSITIES.items():
        mip = RES / f"mipmap-{name}"
        mip.mkdir(parents=True, exist_ok=True)
        size = round(FOREGROUND_DP * scale)
        render(alpha, ICON_COLOR, size, FOREGROUND_CONTENT).save(mip / "ic_launcher_foreground.png", optimize=True)
        render(alpha, (255, 255, 255), size, FOREGROUND_CONTENT).save(mip / "ic_launcher_monochrome.png", optimize=True)
        drw = RES / f"drawable-{name}"
        drw.mkdir(parents=True, exist_ok=True)
        render(alpha, (255, 255, 255), round(STATUS_DP * scale), STATUS_CONTENT).save(drw / "ic_stat_alarm.png", optimize=True)
    print("generated icons under", RES)


if __name__ == "__main__":
    main()
