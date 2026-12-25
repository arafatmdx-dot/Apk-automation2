#!/bin/sh
# Needs Mono (mcs). Output: "HR Assistant.exe"
mcs -langversion:7 -sdk:4.5 -target:winexe -platform:x64 -out:"HR Assistant.exe" -r:System.IO.Compression -r:System.IO.Compression.FileSystem -r:System.Xml -r:System.Security -r:System.Windows.Forms -r:System.Drawing -r:Accessibility -r:System.Web.Extensions src/Logic.cs src/Atl.cs src/Look.cs src/Phone.cs src/Ui.cs
