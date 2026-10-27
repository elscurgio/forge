@echo off
rem Lance Forge Adventure (choisir le plan Dominaria dans les options, puis Nouvelle partie, mode Commander).
rem Lance depuis forge-gui, ou Adventure trouve son dossier res.
rem Si le jar n'existe pas encore, il est construit d'abord.

set "JAR=%~dp0forge-gui-mobile-dev\target\forge-gui-mobile-dev-2.0.16-SNAPSHOT-jar-with-dependencies.jar"

if not exist "%JAR%" (
    echo Construction de Forge Adventure...
    pushd "%~dp0"
    call mvn -B -o -pl forge-gui-mobile-dev -am package -DskipTests -P windows-linux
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
