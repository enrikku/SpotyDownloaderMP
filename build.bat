@echo off
setlocal

set "PROJECT=SpotyDownloaderMP\SpotyDownloaderMP.csproj"
set "OUTPUT=dist"

echo ==^> Limpiando dist anterior...
if exist "%OUTPUT%" rmdir /s /q "%OUTPUT%"
mkdir "%OUTPUT%"

call :build win-x64 windows-x64 || goto :error
call :build linux-x64 linux-x64 || goto :error
call :build linux-arm64 linux-arm64 || goto :error
call :build osx-x64 macos-x64 || goto :error
call :build osx-arm64 macos-arm64 || goto :error

echo.
echo Build completado:
dir /b "%OUTPUT%\*.tar.gz" "%OUTPUT%\*.zip"
goto :end

REM %1 = runtime identifier, %2 = nombre del paquete
:build
echo.
echo ==^> Compilando para %2...
dotnet publish "%PROJECT%" ^
  -c Release ^
  -r %1 ^
  --self-contained true ^
  -p:PublishSingleFile=true ^
  -p:DebugType=None ^
  -p:DebugSymbols=false ^
  -o "%OUTPUT%\%1"
if errorlevel 1 exit /b 1

echo ==^> Empaquetando %2...
if "%1"=="win-x64" (
  REM Windows en .zip usando PowerShell (Compress-Archive)
  powershell -NoProfile -Command "Compress-Archive -Path '%OUTPUT%\%1\*' -DestinationPath '%OUTPUT%\SpotyDownloaderMP-%2.zip' -Force"
) else (
  REM El resto en .tar.gz (tar viene incluido en Windows 10/11)
  tar -czf "%OUTPUT%\SpotyDownloaderMP-%2.tar.gz" -C "%OUTPUT%\%1" .
)
if errorlevel 1 exit /b 1
exit /b 0

:error
echo.
echo Ocurrio un error durante el build.
exit /b 1

:end
endlocal
