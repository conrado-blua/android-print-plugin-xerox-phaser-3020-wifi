# Xerox Phaser 3020 — Android Print Plugin

Print from Android to a Xerox Phaser 3020 over Wi-Fi. No cloud, no accounts, no third-party servers. Just local printing.

This project is a fork of [pirvu/android-print-plugin-xerox-workcenter-3025-wifi](https://github.com/pirvu/android-print-plugin-xerox-workcenter-3025-wifi), adapted for the Xerox Phaser 3020 (Wi-Fi model). The scanning module was removed, since the Phaser 3020 is a print-only printer, and the interface was simplified and restyled.

## Install

### Step 1: Download the APK

Download the latest APK from the [Releases page](https://github.com/conrado-blua/android-print-plugin-xerox-phaser-3020-wifi/releases/latest) (the file ending in `.apk`, not the "Source code" files).

### Step 2: Install on your phone

1. Transfer the APK to your phone (or download it directly from the phone)
2. Open the APK file
3. If prompted, allow installation from unknown sources:
   - Android 8+: tap Settings and enable "Allow from this source"
   - Older Android: Settings > Security > Unknown sources
4. Tap Install

If you have another version of this app already installed, uninstall it first.

### Step 3: Set up the printer

1. Open the Xerox 3020 Print Plugin app
2. Set your Printer IP Address (you can find it by printing the printer's configuration report, or in your router's connected devices list)
3. Tap Test Network Connection to verify the printer is reachable

### Step 4: Enable the print service

1. Go to Android Settings
2. Navigate to Connected devices > Printing (or search for "Printing")
3. Find Xerox 3020 Print Plugin and turn it ON

This step is required. Android won't use the plugin until you enable it.

### Step 5: Print

Open any document, photo, or web page, tap Share or Print, and select Xerox Phaser 3020 as the printer.

## Features

- Print from any app that supports Android's print system
- 100% local: talks directly to the printer over your Wi-Fi network
- Network diagnostics: test connectivity to your printer with one tap
- Test pages: verify the connection works before printing real documents
- Job history: see what you printed and whether it succeeded
- Notifications when a print job completes or fails

## How it works

The plugin acts as an Android Print Service. When you print from any app:

1. Android renders the document to PDF
2. The plugin renders each page to a 600 DPI bitmap
3. The bitmaps are encoded as URF
4. The data is sent to the printer via IPP on port 631

## Compatibility

| | |
|---|---|
| Printer | Xerox Phaser 3020 (Wi-Fi model) |
| Android | 8.0 (Oreo) and above |
| Paper sizes | A4, US Letter, A5 |
| Print quality | 600 DPI, grayscale (monochrome printer) |
| Connection | Wi-Fi (printer and phone must
