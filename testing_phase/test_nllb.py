"""Desktop smoke test: NLLB hin_Deva / eng_Latn -> kan_Knda via CTranslate2."""

from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MODEL_DIR = ROOT / "models" / "nllb-600m-ct2-int8"

SRC_LANG = "hin_Deva"
TGT_LANG = "kan_Knda"

SAMPLES = [
    ("hin_Deva", "अच्छे से साफ करो"),
    ("hin_Deva", "मुझे गंदा कपड़ा पहनना है"),
    ("eng_Latn", "clean the room properly"),
    ("eng_Latn", "mujhe kapda dhona hai"),
]


def translate(translator, tokenizer, text: str, src_lang: str, tgt_lang: str) -> str:
    import ctranslate2

    tokenizer.src_lang = src_lang
    source = tokenizer.convert_ids_to_tokens(tokenizer.encode(text))
    results = translator.translate_batch(
        [source],
        target_prefix=[[tgt_lang]],
        beam_size=1,
        max_decoding_length=128,
    )
    if not results or not results[0].hypotheses:
        return ""
    hyp = results[0].hypotheses[0]
    # Drop leading target lang token if present
    if hyp and hyp[0] == tgt_lang:
        hyp = hyp[1:]
    tokens = [t for t in hyp if t not in (tgt_lang, "</s>", "<s>")]
    return tokenizer.decode(
        tokenizer.convert_tokens_to_ids(tokens),
        skip_special_tokens=True,
        clean_up_tokenization_spaces=True,
    )


def main() -> int:
    if not MODEL_DIR.is_dir() or not (MODEL_DIR / "model.bin").exists():
        print(f"Model not found at {MODEL_DIR}")
        print("Run: python scripts/download_nllb_model.py")
        return 1

    import ctranslate2
    from transformers import NllbTokenizer

    spm = MODEL_DIR / "shared.spm"
    if not spm.exists():
        spm = MODEL_DIR / "sentencepiece.bpe.model"
    if not spm.exists():
        print("Missing shared.spm — run scripts/download_nllb_model.py")
        return 1

    print(f"Loading {MODEL_DIR} ...")
    translator = ctranslate2.Translator(str(MODEL_DIR), device="cpu")
    tokenizer = NllbTokenizer(vocab_file=str(spm))

    for src_lang, text in SAMPLES:
        out = translate(translator, tokenizer, text, src_lang, TGT_LANG)
        print(f"\n[{src_lang}] {text}")
        print(f"[{TGT_LANG}] {out}")

    return 0


if __name__ == "__main__":
    sys.exit(main())
