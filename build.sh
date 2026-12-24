#!/bin/sh
# Needs Mono (mcs). Output: ATL_HR_Helper.exe
mcs -langversion:7 -sdk:4.5 -target:winexe -platform:x64 -out:ATL_HR_Helper.exe -r:System.IO.Compression -r:System.IO.Compression.FileSystem -r:System.Xml -r:System.Security -r:System.Windows.Forms -r:System.Drawing -r:Accessibility src/Logic.cs src/Atl.cs src/Ui.cs
