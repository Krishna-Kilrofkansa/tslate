#!/usr/bin/env python3
"""Download NLLB-200 distilled 600M CT2 INT8 for hi→kn offline translation."""

from __future__ import annotations

import argparse
import shutil
import sys
from pathlib import Path

REPO_ID = "AlaminI/nllb-200-600M-ct2-int8"
DEFAULT_OUT = Path(__file__).resolve().parent.parent / "models" / "nllb-600m-ct2-int8"


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--out",
        type=Path,
        default=DEFAULT_OUT,
        help=f"Output directory (default: {DEFAULT_OUT})",
    )
    parser.add_argument(
        "--repo",
        default=REPO_ID,
        help=f"Hugging Face repo id (default: {REPO_ID})",
    )
    args = parser.parse_args()

    try:
        from huggingface_hub import snapshot_download
    except ImportError:
        print("Install huggingface_hub: pip install huggingface_hub", file=sys.stderr)
        return 1

    out_dir: Path = args.out
    out_dir.mkdir(parents=True, exist_ok=True)

    print(f"Downloading {args.repo} -> {out_dir}")
    snapshot_download(
        repo_id=args.repo,
        local_dir=str(out_dir),
        local_dir_use_symlinks=False,
    )

    # Normalize SentencePiece filename for Android JNI
    spm_candidates = list(out_dir.glob("*.spm")) + list(out_dir.glob("**/shared.spm"))
    if not spm_candidates:
        for name in ("spiece.model", "sentencepiece.bpe.model"):
            p = out_dir / name
            if p.exists():
                spm_candidates.append(p)
                break

    canonical = out_dir / "shared.spm"
    if spm_candidates:
        src = spm_candidates[0]
        if src.resolve() != canonical.resolve():
            shutil.copy2(src, canonical)
        print(f"Tokenizer: {canonical}")
    elif not canonical.exists():
        print("Fetching sentencepiece.bpe.model from facebook/nllb-200-distilled-600M ...")
        from huggingface_hub import hf_hub_download

        sp_path = hf_hub_download(
            repo_id="facebook/nllb-200-distilled-600M",
            filename="sentencepiece.bpe.model",
            local_dir=str(out_dir),
        )
        shutil.copy2(sp_path, canonical)
        print(f"Tokenizer: {canonical}")

    model_bin = out_dir / "model.bin"
    if not model_bin.exists():
        print("WARNING: model.bin not found — download may be incomplete.", file=sys.stderr)
        return 1

    size_mb = model_bin.stat().st_size / (1024 * 1024)
    print(f"OK: model.bin ({size_mb:.1f} MB)")
    print(f"Deploy: adb push \"{out_dir}\" /data/data/com.tslate.app/files/nllb-600m-ct2-int8")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
