[Setup]
AppName=G134_Ultimate_Studio
AppVersion=42.2
DefaultDirName={autopf}\G134_Ultimate_Studio
DefaultGroupName=G134
UninstallDisplayIcon={app}\super_uploader.exe
Compression=lzma2
SolidCompression=yes
OutputDir=user_output
OutputBaseFilename=G134_Ultimate_Studio_Setup
; Указываем имя вашей иконки из папки
SetupIconFile=G134_Ultimate_Studio.ico 

[Files]
; Указываем путь к EXE (у вас он лежит в той же папке, что и .iss)
Source: "super_uploader.exe"; DestDir: "{app}"; Flags: ignoreversion
; Если программе нужны ffmpeg, ffplay и ffprobe, их тоже нужно включить:
Source: "ffmpeg.exe"; DestDir: "{app}"; Flags: ignoreversion
Source: "ffplay.exe"; DestDir: "{app}"; Flags: ignoreversion
Source: "ffprobe.exe"; DestDir: "{app}"; Flags: ignoreversion

[Icons]
; Ярлыки
Name: "{group}\G134 Ultimate Studio"; Filename: "{app}\super_uploader.exe"
Name: "{autodesktop}\G134 Ultimate Studio"; Filename: "{app}\super_uploader.exe"; IconFilename: "{app}\G134_Ultimate_Studio.ico"

[Run]
; Запуск после установки
Filename: "{app}\super_uploader.exe"; Description: "Запустить G134 Ultimate Studio"; Flags: nowait postinstall skipifsilent
