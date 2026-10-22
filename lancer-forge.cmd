@echo off
rem Lance Forge desktop depuis forge-gui, ou Forge trouve son dossier res.
rem Si le jar n'existe pas encore, il est construit d'abord (environ 1 minute).

set "JAR=%~dp0forge-gui-desktop\target\forge-gui-desktop-2.0.16-SNAPSHOT-jar-with-dependencies.jar"

if not exist "%JAR%" (
    echo Construction de Forge...
    pushd "%~dp0"
    call mvn -B -o -pl forge-gui-desktop -am package -DskipTests -P windows-linux
    popd
    if not exist "%JAR%" (
        echo La construction a echoue.
        pause
        exit /b 1
    )
)

pushd "%~dp0forge-gui"
java -Xmx4096m -Dio.netty.tryReflectionSetAccessible=true -Dfile.encoding=UTF-8 -jar "%JAR%"
if errorlevel 1 pause
popd
