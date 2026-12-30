// Generate a per-environment, host-key pinned Windows launcher. No private keys.
import { readFileSync, writeFileSync } from 'node:fs';
const [env, user, output] = process.argv.slice(2);
if (!/^ccarenv_[a-zA-Z0-9_-]+$/.test(env ?? '') || !/^[a-z][a-z0-9_-]*$/.test(user ?? '') || !output?.endsWith('.cmd'))
  throw Error('Gunakan node scripts/mobile-windows.mjs ENV_ID USER OUTPUT.cmd');
const [type, key] = readFileSync('/run/codex-ssh/host_key.pub', 'utf8').trim().split(/\s+/);
if (type !== 'ssh-ed25519' || !/^[a-zA-Z0-9+/]+=*$/.test(key)) throw Error('Kunci publik SSH tidak sesuai.');
const script = String.raw`@echo off
setlocal EnableExtensions DisableDelayedExpansion
title Lajur - Uji online di HP
set "known="
set "PATH=%PATH%;%LOCALAPPDATA%\Android\Sdk\platform-tools;%USERPROFILE%\platform-tools;%USERPROFILE%\Downloads\platform-tools"
where adb.exe >nul 2>&1 || (echo Taruh berkas ini di folder platform-tools yang berisi adb.exe dan buka kembali. & goto fail)
where ssh.exe >nul 2>&1 || (echo OpenSSH Client Windows belum tersedia. & goto fail)
where curl.exe >nul 2>&1 || (echo curl.exe Windows belum tersedia. & goto fail)
adb.exe -d get-state | findstr /x device >nul || (echo Sambungkan satu HP lewat USB dan izinkan debugging pada komputer sendiri. & goto fail)
set "known=%TEMP%\lajur-%RANDOM%-%RANDOM%.pub"
> "%known%" echo lajur-cloud ${type} ${key}
if errorlevel 1 goto fail
set "trusted=%known:\=/%"
set "ports=-L 127.0.0.1:8090:127.0.0.1:8090 -L 127.0.0.1:8091:127.0.0.1:8091"
set "opts=-N -T -o HostKeyAlias=lajur-cloud -o StrictHostKeyChecking=yes -o ExitOnForwardFailure=yes -o ServerAliveInterval=20 -o ServerAliveCountMax=3"
for %%P in (8090 8091) do (
  curl.exe -q -s --noproxy "*" --max-time 2 http://127.0.0.1:%%P/ -o NUL && (echo Port %%P sudah terpakai. Tutup sambungan sebelumnya. & goto fail)
)
echo Membuka sambungan privat. Biarkan jendela SSH kedua tetap terbuka.
ssh.exe -G lajur 2>nul | findstr /i /b /c:"proxycommand " >nul && goto profile
where codex >nul 2>&1 || (echo Di Codex, buka rincian lingkungan, pilih Set up SSH dan buat profil bernama lajur. & goto fail)
start "Lajur - SSH" ssh.exe %opts% -o "UserKnownHostsFile='%trusted%'" -o "ProxyCommand=codex tcp-tunnel --environment-id %%n" %ports% ${user}@${env}
goto wait
:profile
start "Lajur - SSH" ssh.exe %opts% -o "UserKnownHostsFile='%trusted%'" %ports% lajur
:wait
for /L %%i in (1,1,45) do (
  curl.exe -qfsS --noproxy "*" --max-time 2 http://127.0.0.1:8091/status 2>nul | findstr /c:"packager-status:running" >nul && goto ready
  timeout /t 1 /nobreak >nul
)
echo Sambungan belum siap. Periksa akun Codex, profil SSH lajur, dan server di Cloud.
goto fail
:ready
curl.exe -qfsS --noproxy "*" --max-time 5 http://127.0.0.1:8090/api/v1/models/currencies | findstr IDR >nul || (echo Server rupiah belum siap. & goto fail)
adb.exe -d reverse --no-rebind tcp:8090 tcp:8090 || (echo Port HP 8090 sudah dipakai. & goto fail)
adb.exe -d reverse --no-rebind tcp:8091 tcp:8091 || (adb.exe -d reverse --remove tcp:8090 & goto fail)
if /i "%~1"=="native" (
  adb.exe -d shell am start -a android.intent.action.VIEW -d "lajur-dev://expo-development-client/?url=http://127.0.0.1:8091" -p id.lajur.mobile.dev
) else (
  adb.exe -d shell am start -a android.intent.action.VIEW -d http://127.0.0.1:8091/
)
echo Gunakan data uji saja. Saat selesai, tekan tombol di sini lalu tutup jendela SSH.
pause
adb.exe -d reverse --remove tcp:8091
adb.exe -d reverse --remove tcp:8090
del "%known%"
exit /b 0
:fail
if defined known del "%known%" 2>nul
echo Tutup jendela SSH Lajur jika ada, lalu ulangi setelah masalah diperbaiki.
pause
exit /b 1
`;
writeFileSync(output, script.replace(/\r?\n/g, '\r\n'), { mode: 0o600 });
