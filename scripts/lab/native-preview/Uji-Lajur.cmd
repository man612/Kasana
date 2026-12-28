@echo off
setlocal
cd /d "%~dp0"
echo Pengujian offline Lajur Profile khusus Moto G45 5G.
echo Buka kunci HP dan biarkan layar selama pengukuran, sekitar 4 menit.
echo Skrip memasang paket Profile terpisah dan menyimpan hasil CSV di folder ini.
echo Tekan Ctrl+C untuk membatalkan.
timeout /t 5 /nobreak >nul
where python.exe >nul 2>nul
if errorlevel 1 (
  py -3 -I -B "%~dp0measure-g45.py"
) else (
  python.exe -I -B "%~dp0measure-g45.py"
)
if errorlevel 1 echo Pengujian belum selesai. Lihat pesan di atas.
pause
