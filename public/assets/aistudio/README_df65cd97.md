# TidyBoxHub — Windows & macOS Desktop App

100% Local-First private file engineering, exact & perceptual visual image deduplication, smart categorization, PDF processing, folder flattening, and custom JSON rule sorting for Windows and macOS.

## Features
- **Multi-Stage & Visual Deduplication**: Size -> 8KB partial MD5 -> full BLAKE2b content hash, plus perceptual `dHash` visual similarity detection for photos with thumbnail review.
- **Smart Categorization**: Automatically sorts into `Legal_and_IDs`, `Media_and_Scans`, and `General_Files`.
- **PDF Processing (PyMuPDF)**: Merge PDFs per subfolder or individual picked PDFs (`TidyBoxHub_مدمج.pdf`) and extract UTF-8 `.txt` files locally.
- **Cleanup & Flattening**: Flatten nested folders into root with collision-safe suffixes and remove empty subdirectories.
- **Custom Rules Sorting + JSON Presets**: Priority-ordered keyword, extension, and path fragment rules with JSON import/export compatible with the Android app.
- **Safety Layer**: Mandatory **Dry-Run Preview** modal before executing changes and a persistent **1-Click Undo Journal** (`~/.tidyboxhub/undo_journal.json`).

## Run Directly
```bash
pip install --only-binary=pymupdf,PyMuPDFb -r requirements.txt
python filecraft_desktop.py
```

## Build Installers
- **Windows (`.exe`)**: Run `build_windows.bat` -> produces `dist\TidyBoxHub.exe`
- **macOS (`.app` & `.dmg`)**: Run `chmod +x build_macos.sh && ./build_macos.sh` -> produces `dist/TidyBoxHub.app` and `dist/TidyBoxHub.dmg`
