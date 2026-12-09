@echo off
rem Compiles the game together with the self tests and runs them.
cd /d "%~dp0"
if exist out-test rmdir /s /q out-test
javac --release 17 -encoding UTF-8 -d out-test src\signalmaze\*.java src\signalmaze\cloud\*.java src\signalmaze\controller\*.java src\signalmaze\exceptions\*.java src\signalmaze\model\*.java src\signalmaze\util\*.java src\signalmaze\view\*.java test\signalmaze\model\*.java test\signalmaze\cloud\*.java
if errorlevel 1 (
    echo Compilation failed.
    exit /b 1
)
java -cp out-test signalmaze.model.SelfTest
