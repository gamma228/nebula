; Inno Setup 6 Script for Nebula VPN Windows Desktop Client
#define MyAppName "Nebula VPN"
#define MyAppVersion "2.0.6"
#define MyAppPublisher "Nebula"
#define MyAppURL "https://github.com/gamma228/nebula"
#define MyAppExeName "Nebula.exe"
#define SourceAppDir "..\..\desktop\build\compose\binaries\main\app\Nebula"

[Setup]
AppId={{6C31E560-A6E3-4D88-BA54-FA78B0971485}
AppName={#MyAppName}
AppVersion={#MyAppVersion}
AppPublisher={#MyAppPublisher}
AppPublisherURL={#MyAppURL}
AppSupportURL={#MyAppURL}
AppUpdatesURL={#MyAppURL}
DefaultDirName={autopf}\{#MyAppName}
DefaultGroupName={#MyAppName}
DisableProgramGroupPage=yes
LicenseFile=..\..\LICENSE
OutputDir=..\..\release
OutputBaseFilename=Nebula-Setup-{#MyAppVersion}
SetupIconFile=app.ico
WizardSmallImageFile=wizard_small.bmp
WizardImageFile=wizard_side.bmp
WizardStyle=modern
Compression=lzma2/ultra64
SolidCompression=yes
ArchitecturesInstallIn64BitMode=x64compatible
ArchitecturesAllowed=x64compatible
PrivilegesRequired=lowest
PrivilegesRequiredOverridesAllowed=dialog commandline
AppMutex=NebulaVPNAppMutex
CloseApplications=yes
RestartApplications=yes
UninstallDisplayIcon={app}\{#MyAppExeName}
VersionInfoVersion={#MyAppVersion}.0
VersionInfoCompany={#MyAppPublisher}
VersionInfoDescription=Nebula VPN Universal Desktop Client
VersionInfoCopyright=Copyright (C) 2026 Nebula Project

[Languages]
Name: "english"; MessagesFile: "compiler:Default.isl"
Name: "russian"; MessagesFile: "compiler:Languages\Russian.isl"
Name: "ukrainian"; MessagesFile: "compiler:Languages\Ukrainian.isl"
Name: "german"; MessagesFile: "compiler:Languages\German.isl"

[Tasks]
Name: "desktopicon"; Description: "{cm:CreateDesktopIcon}"; GroupDescription: "{cm:AdditionalIcons}"; Flags: checkedonce
Name: "startmenuicon"; Description: "Create Start Menu shortcut"; GroupDescription: "{cm:AdditionalIcons}"; Flags: checkedonce
Name: "autostart"; Description: "Start Nebula automatically with Windows (minimized to tray)"; Flags: unchecked
Name: "protocolassoc"; Description: "Associate vless://, vmess://, and subscription links with Nebula"; Flags: checkedonce

[InstallDelete]
Type: files; Name: "{app}\app\desktop-*.jar"
Type: files; Name: "{app}\app\core-*.jar"

[Files]
Source: "app.ico"; DestDir: "{app}"; DestName: "Nebula.ico"; Flags: ignoreversion
Source: "{#SourceAppDir}\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs
Source: "Repair-Internet.bat"; DestDir: "{app}"; Flags: ignoreversion

[Icons]
Name: "{autodesktop}\{#MyAppName}"; Filename: "{app}\{#MyAppExeName}"; IconFilename: "{app}\Nebula.ico"; Tasks: desktopicon
Name: "{autoprograms}\{#MyAppName}\{#MyAppName}"; Filename: "{app}\{#MyAppExeName}"; IconFilename: "{app}\Nebula.ico"; Tasks: startmenuicon
Name: "{autoprograms}\{#MyAppName}\Repair Internet (Восстановить интернет)"; Filename: "{app}\Repair-Internet.bat"; Tasks: startmenuicon
Name: "{autoprograms}\{#MyAppName}\Uninstall Nebula"; Filename: "{uninstallexe}"; Tasks: startmenuicon

[Registry]
; Autostart
Root: HKCU; Subkey: "Software\Microsoft\Windows\CurrentVersion\Run"; ValueType: string; ValueName: "NebulaVPN"; ValueData: """{app}\{#MyAppExeName}"" --minimized"; Flags: uninsdeletevalue; Tasks: autostart

; Deep link protocol handler: vless://
Root: HKA; Subkey: "Software\Classes\vless"; ValueType: string; ValueName: ""; ValueData: "URL:Nebula VLESS Protocol"; Flags: uninsdeletekey; Tasks: protocolassoc
Root: HKA; Subkey: "Software\Classes\vless"; ValueType: string; ValueName: "URL Protocol"; ValueData: ""; Flags: uninsdeletekey; Tasks: protocolassoc
Root: HKA; Subkey: "Software\Classes\vless\DefaultIcon"; ValueType: string; ValueName: ""; ValueData: """{app}\Nebula.ico"""; Flags: uninsdeletekey; Tasks: protocolassoc
Root: HKA; Subkey: "Software\Classes\vless\shell\open\command"; ValueType: string; ValueName: ""; ValueData: """{app}\{#MyAppExeName}"" ""%1"""; Flags: uninsdeletekey; Tasks: protocolassoc

; Deep link protocol handler: vmess://
Root: HKA; Subkey: "Software\Classes\vmess"; ValueType: string; ValueName: ""; ValueData: "URL:Nebula VMess Protocol"; Flags: uninsdeletekey; Tasks: protocolassoc
Root: HKA; Subkey: "Software\Classes\vmess"; ValueType: string; ValueName: "URL Protocol"; ValueData: ""; Flags: uninsdeletekey; Tasks: protocolassoc
Root: HKA; Subkey: "Software\Classes\vmess\DefaultIcon"; ValueType: string; ValueName: ""; ValueData: """{app}\Nebula.ico"""; Flags: uninsdeletekey; Tasks: protocolassoc
Root: HKA; Subkey: "Software\Classes\vmess\shell\open\command"; ValueType: string; ValueName: ""; ValueData: """{app}\{#MyAppExeName}"" ""%1"""; Flags: uninsdeletekey; Tasks: protocolassoc

[Run]
Filename: "{app}\{#MyAppExeName}"; Description: "{cm:LaunchProgram,{#StringChange(MyAppName, '&', '&&')}}"; Flags: nowait postinstall skipifsilent
Filename: "{app}\{#MyAppExeName}"; Flags: nowait postinstall skipifnotsilent

[UninstallRun]
; Restore only an outstanding Nebula proxy session while its journal is available.
Filename: "{app}\{#MyAppExeName}"; Parameters: "--repair-network"; Flags: runhidden waituntilterminated; RunOnceId: "RestoreNebulaProxy"
