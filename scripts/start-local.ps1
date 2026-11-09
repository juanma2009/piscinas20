param(
    [ValidateSet('company', 'superadmin')]
    [string] $Mode = 'company'
)

$projectRoot = Split-Path -Parent $PSScriptRoot
$jar = Join-Path $projectRoot 'target/spring-boot-data-jpa-0.0.1-SNAPSHOT.jar'
if (-not (Test-Path -LiteralPath $jar)) {
    throw 'Falta el JAR. Ejecuta mvn package -DskipTests antes de iniciar la aplicación.'
}

Push-Location $projectRoot
try {
    & java -jar $jar "--spring.profiles.active=dev,$Mode"
} finally {
    Pop-Location
}
