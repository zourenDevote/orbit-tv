import argparse
import shutil
import subprocess
import zipfile

import pytest

from tools.build_bootanimation import (
    build_animation,
    build_desc,
    create_zip,
    extract_frames,
    extract_frames_from_images,
    parse_resolution,
    validate_zip,
)

MINIMAL_PNG = bytes.fromhex(
    "89504e470d0a1a0a0000000d49484452000000010000000108060000001f15c489"
    "0000000d49444154789c6360000000020001e221bc330000000049454e44ae426082"
)


def test_build_desc_default_part():
    assert build_desc(1920, 1080, 30, [(1, 0)]) == "1920 1080 30\np 1 0 part0\n"


def test_build_desc_multiple_parts():
    assert (
        build_desc(3840, 2160, 60, [(1, 0), (2, 10)])
        == "3840 2160 60\np 1 0 part0\np 2 10 part1\n"
    )


def test_create_zip_uses_store_mode(tmp_path):
    staging = tmp_path / "staging"
    (staging / "part0").mkdir(parents=True)
    (staging / "desc.txt").write_text("1920 1080 30\np 1 0 part0\n", encoding="utf-8")
    (staging / "part0" / "0001.png").write_bytes(MINIMAL_PNG)

    out = create_zip(staging, tmp_path / "bootanimation.zip")

    with zipfile.ZipFile(out) as zf:
        assert set(zf.namelist()) == {"desc.txt", "part0/0001.png"}
        assert all(info.compress_type == zipfile.ZIP_STORED for info in zf.infolist())


def test_validate_zip_rejects_deflated_entries(tmp_path):
    bad = tmp_path / "bad.zip"
    with zipfile.ZipFile(bad, "w", zipfile.ZIP_DEFLATED) as zf:
        zf.writestr("desc.txt", "1920 1080 30\np 1 0 part0\n")
        zf.writestr("part0/0001.png", MINIMAL_PNG)
    with pytest.raises(ValueError, match="压缩"):
        validate_zip(bad)


def test_validate_zip_requires_desc_txt(tmp_path):
    bad = tmp_path / "bad.zip"
    with zipfile.ZipFile(bad, "w", zipfile.ZIP_STORED) as zf:
        zf.writestr("part0/0001.png", MINIMAL_PNG)
    with pytest.raises(ValueError, match="desc.txt"):
        validate_zip(bad)


def test_validate_zip_requires_part0(tmp_path):
    bad = tmp_path / "bad.zip"
    with zipfile.ZipFile(bad, "w", zipfile.ZIP_STORED) as zf:
        zf.writestr("desc.txt", "1920 1080 30\np 1 0 part0\n")
    with pytest.raises(ValueError, match="part0/"):
        validate_zip(bad)


def test_extract_frames_builds_ffmpeg_command(tmp_path, monkeypatch):
    calls = []
    monkeypatch.setattr(
        "tools.build_bootanimation.subprocess.run",
        lambda cmd, check: calls.append(cmd),
    )

    extract_frames(tmp_path / "in.mp4", 1920, 1080, 30, tmp_path / "out")

    cmd = calls[0]
    assert cmd[0] == "ffmpeg"
    assert "scale=1920:1080" in cmd
    assert "-r" in cmd and "30" in cmd
    assert str(tmp_path / "out" / "%04d.png") in cmd


def test_extract_frames_from_images_uses_glob(tmp_path, monkeypatch):
    images = tmp_path / "imgs"
    images.mkdir()
    (images / "1.png").write_bytes(MINIMAL_PNG)
    calls = []
    monkeypatch.setattr(
        "tools.build_bootanimation.subprocess.run",
        lambda cmd, check: calls.append(cmd),
    )

    extract_frames_from_images(images, 3840, 2160, 60, tmp_path / "out")

    cmd = calls[0]
    assert "glob" in cmd
    assert str(images / "*.png") in cmd
    assert "scale=3840:2160" in cmd


def test_extract_frames_from_images_rejects_empty_dir(tmp_path):
    images = tmp_path / "empty"
    images.mkdir()
    with pytest.raises(SystemExit):
        extract_frames_from_images(images, 1920, 1080, 30, tmp_path / "out")


def test_parse_resolution_ok():
    assert parse_resolution("1920x1080") == (1920, 1080)


def test_parse_resolution_rejects_bad_format():
    with pytest.raises(argparse.ArgumentTypeError):
        parse_resolution("1920")


@pytest.mark.skipif(shutil.which("ffmpeg") is None, reason="需要 ffmpeg")
def test_build_animation_end_to_end(tmp_path):
    video = tmp_path / "in.mp4"
    subprocess.run(
        ["ffmpeg", "-y", "-f", "lavfi", "-i", "color=c=red:s=320x240:d=1",
         "-r", "10", str(video)],
        check=True, capture_output=True,
    )

    out = build_animation(
        video=video, images_dir=None, width=320, height=240, fps=10,
        output=tmp_path / "bootanimation.zip",
    )

    validate_zip(out)
    with zipfile.ZipFile(out) as zf:
        assert "desc.txt" in zf.namelist()
        assert zf.read("desc.txt").decode() == "320 240 10\np 1 0 part0\n"
        assert any(n.startswith("part0/") for n in zf.namelist())
