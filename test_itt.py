import sys
sys.stdout.reconfigure(encoding='utf-8')

import sentencepiece as spm
from IndicTransToolkit import IndicProcessor

ip = IndicProcessor(inference=True)

sentences = ["मेरा नाम आकर्षक है"]
src_lang = "hin_Deva"
tgt_lang = "kan_Knda"

batch = ip.preprocess_batch(sentences, src_lang=src_lang, tgt_lang=tgt_lang)
print("Preprocessed String:", batch)

sp = spm.SentencePieceProcessor()
sp.Load(r"C:\projects\tslate\testing_phase\indictrans2_ct2\model.SRC")

pieces = sp.EncodeAsPieces(batch[0])
print("Source SPM Pieces:", pieces)
