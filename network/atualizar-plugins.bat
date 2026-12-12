@echo off
powershell -NoProfile -ExecutionPolicy Bypass -Command "& '%~dp0atualizar.ps1' %*; Read-Host 'Enter para fechar'"
