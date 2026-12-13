"""将图片序列或视频转换为 Android bootanimation.zip。"""

import argparse
import shutil
import subprocess
import tempfile
import zipfile
from pathlib import Path

IMAGE_SUFFIXES = {".png", ".jpg", ".jpeg", ".bmp", ".webp"}


def build_desc(width: int, height: int, fps: int, parts: list[tuple[int, int]]) -> str:
    """生成 desc.txt 内容。parts: [(循环次数, 暂停帧数), ...] 对应 part0, part1..."""
    lines = [f"{width} {height} {fps}"]
    for index, (loops, pause) in enumerate(parts):
        lines.append(f"p {loops} {pause} part{index}")
    return "\n".join(lines) + "\n"


def create_zip(staging_dir: Path, output: Path) -> Path:
    """将 staging 目录以 ZIP_STORED（不压缩）打包，bootanimation 要求。"""
    output.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(output, "w", zipfile.ZIP_STORED) as zf:
        for path in sorted(staging_dir.rglob("*")):
            if path.is_file():
                zf.write(path, path.relative_to(staging_dir).as_posix())
    return output


def validate_zip(zip_path: Path) -> None:
    """校验 zip 结构：必须含 desc.txt、part0/ 帧且全部未压缩。"""
    with zipfile.ZipFile(zip_path) as zf:
        names = set(zf.namelist())
        if "desc.txt" not in names:
            raise ValueError("bootanimation.zip 缺少 desc.txt")
        if not any(name.startswith("part0/") for name in names):
            raise ValueError("bootanimation.zip 缺少 part0/ 帧目录")
        for info in zf.infolist():
            if info.compress_type != zipfile.ZIP_STORED:
                raise ValueError(
                    f"{info.filename} 被压缩了，bootanimation.zip 必须全部以 ZIP_STORED 打包"
                )


def extract_frames(video: Path, width: int, height: int, fps: int, out_dir: Path) -> None:
    """用 ffmpeg 从视频抽帧并缩放到目标分辨率，输出 out_dir/%04d.png。"""
    out_dir.mkdir(parents=True, exist_ok=True)
    cmd = [
        "ffmpeg", "-y", "-i", str(video),
        "-vf", f"scale={width}:{height}",
        "-r", str(fps),
        str(out_dir / "%04d.png"),
    ]
    subprocess.run(cmd, check=True)


def extract_frames_from_images(
    images_dir: Path, width: int, height: int, fps: int, out_dir: Path
) -> None:
    """用 ffmpeg 把图片序列统一缩放/定帧后输出 out_dir/%04d.png。"""
    files = sorted(
        p for p in images_dir.iterdir() if p.suffix.lower() in IMAGE_SUFFIXES
    )
    if not files:
        raise SystemExit(f"图片目录中没有可用图片：{images_dir}")
    out_dir.mkdir(parents=True, exist_ok=True)
    cmd = [
        "ffmpeg", "-y", "-pattern_type", "glob", "-i", str(images_dir / "*.png"),
        "-vf", f"scale={width}:{height}",
        "-r", str(fps),
        str(out_dir / "%04d.png"),
    ]
    subprocess.run(cmd, check=True)


def parse_resolution(text: str) -> tuple[int, int]:
    try:
        width_text, height_text = text.lower().split("x")
        width, height = int(width_text), int(height_text)
    except ValueError as exc:
        raise argparse.ArgumentTypeError(
            f"分辨率格式应为 WxH（如 1920x1080）：{text}"
        ) from exc
    if width <= 0 or height <= 0:
        raise argparse.ArgumentTypeError(f"分辨率必须为正数：{text}")
    return width, height


def build_animation(
    video: Path | None,
    images_dir: Path | None,
    width: int,
    height: int,
    fps: int,
    output: Path,
) -> Path:
    """完整流程：抽帧 → 组装 desc.txt/part0 → 打包 → 校验。"""
    if (video is None) == (images_dir is None):
        raise SystemExit("必须且只能指定 --video 或 --images 其中一个")
    with tempfile.TemporaryDirectory() as tmp_name:
        tmp = Path(tmp_name)
        frames = tmp / "frames"
        if video is not None:
            extract_frames(video, width, height, fps, frames)
        else:
            extract_frames_from_images(images_dir, width, height, fps, frames)

        part0 = tmp / "staging" / "part0"
        part0.mkdir(parents=True)
        copied = 0
        for frame in sorted(frames.iterdir()):
            if frame.suffix.lower() == ".png":
                shutil.copy(frame, part0 / frame.name)
                copied += 1
        if copied == 0:
            raise SystemExit("没有生成任何帧，请检查输入视频/图片")

        (tmp / "staging" / "desc.txt").write_text(
            build_desc(width, height, fps, [(1, 0)]), encoding="utf-8", newline="\n"
        )
        create_zip(tmp / "staging", output)
        validate_zip(output)
    return output


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(
        description="把图片序列或视频转换为 Android bootanimation.zip"
    )
    source = parser.add_mutually_exclusive_group(required=True)
    source.add_argument("--video", type=Path, help="输入视频文件")
    source.add_argument("--images", type=Path, help="输入图片目录（PNG 序列）")
    parser.add_argument("--resolution", type=parse_resolution, default=(1920, 1080),
                        help="目标分辨率 WxH，默认 1920x1080")
    parser.add_argument("--fps", type=int, default=30, help="播放帧率，默认 30")
    parser.add_argument("-o", "--output", type=Path, default=Path("bootanimation.zip"),
                        help="输出 zip 路径")
    args = parser.parse_args(argv)

    width, height = args.resolution
    build_animation(args.video, args.images, width, height, args.fps, args.output)
    print(f"已生成 {args.output}（{width}x{height} @ {args.fps}fps）")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
