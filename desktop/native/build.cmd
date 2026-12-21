@echo off
setlocal
set "locator=%ProgramFiles(x86)%\Microsoft Visual Studio\Installer\vswhere.exe"
for /f "usebackq tokens=*" %%i in (`"%locator%" -latest -products * -requires Microsoft.VisualStudio.Component.VC.Tools.x86.x64 -property installationPath`) do set "tools=%%i"
if not defined tools exit /b 1
call "%tools%\VC\Auxiliary\Build\vcvars64.bat" >nul
if errorlevel 1 exit /b 1
cl.exe /nologo /std:c++17 /W4 /WX /O2 /MT /GS /guard:cf /LD /Brepro "%~dp0guard.cpp" /link /DYNAMICBASE /NXCOMPAT /guard:cf /OUT:NebulaGuard.dll fwpuclnt.lib iphlpapi.lib ws2_32.lib ole32.lib
exit /b %errorlevel%
