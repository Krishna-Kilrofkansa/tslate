import torch
from transformers import pipeline

pipe = pipeline(
    "text-generation",
    model="google/gemma-4-E2B-it",
    device_map="auto",
    torch_dtype=torch.float16
)

prompt = """
Convert this noisy Hinglish/Hindi household speech into proper Kannada meaning.

Input:
अचिक से क्लीन करो
मैंको गन्डा चिब जाएगा

Output:
"""

result = pipe(
    prompt,
    max_new_tokens=100
)

print(result[0]["generated_text"])