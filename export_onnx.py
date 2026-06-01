import os
import torch
from transformers import AutoModelForSeq2SeqLM, AutoTokenizer

model_name = "ai4bharat/indictrans2-indic-indic-dist-320M"
print(f"Loading model {model_name}...")
tokenizer = AutoTokenizer.from_pretrained(model_name, trust_remote_code=True)

try:
    from optimum.onnxruntime import ORTModelForSeq2SeqLM
    print("Using Optimum for ONNX export...")
    ort_model = ORTModelForSeq2SeqLM.from_pretrained(model_name, export=True, trust_remote_code=True)
    
    os.makedirs("models/indictrans2_onnx", exist_ok=True)
    ort_model.save_pretrained("models/indictrans2_onnx")
    tokenizer.save_pretrained("models/indictrans2_onnx")
    print("Successfully exported to ONNX using Optimum!")
except ImportError:
    print("Optimum not found. Attempting manual torch.onnx.export (this might fail for complex seq2seq models).")
    model = AutoModelForSeq2SeqLM.from_pretrained(model_name, trust_remote_code=True)
    dummy_input = tokenizer("hin_Deva kan_Knda Hello", return_tensors="pt")
    print("Please install optimum: pip install optimum[onnxruntime]")
except Exception as e:
    print(f"Export failed: {e}")
