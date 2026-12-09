@echo off
rem Compiles and starts Signal Maze. Needs JDK 17 or newer on PATH.
cd /d "%~dp0"
if exist out rmdir /s /q out
javac --release 17 -encoding UTF-8 -d out src\signalmaze\*.java src\signalmaze\cloud\*.java src\signalmaze\controller\*.java src\signalmaze\exceptions\*.java src\signalmaze\model\*.java src\signalmaze\util\*.java src\signalmaze\view\*.java
if errorlevel 1 (
    echo Compilation failed.
    pause
    exit /b 1
)
java -cp out signalmaze.Main
