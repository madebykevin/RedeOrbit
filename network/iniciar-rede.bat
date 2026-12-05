@echo off
start "Orbit Lobby" cmd /k call "%~dp0servers\lobby\iniciar.bat"
start "Orbit SMP" cmd /k call "%~dp0servers\smp\iniciar.bat"
start "Orbit Creative" cmd /k call "%~dp0servers\creative\iniciar.bat"
start "Orbit Random Kits" cmd /k call "%~dp0servers\randomkits\iniciar.bat"
start "Orbit Velocity" cmd /k call "%~dp0..\velocity\iniciar.bat"
