# Desktop testing scripts

Translation: use NLLB only.

```powershell
.\translation-env\Scripts\python.exe scripts\download_nllb_model.py
.\translation-env\Scripts\python.exe testing_phase\test_nllb.py
```

Deploy to device: `scripts\deploy_nllb_adb.ps1`

IndicTrans2 artifacts were removed from this folder and from app storage.
