@echo off
setlocal
set "JAVA_HOME=C:\Users\manju\.jdks\ms-21.0.11"
set "MAVEN_CMD=C:\Users\manju\.m2\wrapper\dists\apache-maven-3.9.11-bin\6mqf5t809d9geo83kj4ttckcbc\apache-maven-3.9.11\bin\mvn.cmd"
set "PATH=%JAVA_HOME%\bin;%PATH%"

cd /d "%~dp0"
echo Starting Boutique Order Manager on http://localhost:8080 ...
call "%MAVEN_CMD%" spring-boot:run %*
