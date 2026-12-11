param([string]$DockerCommand = 'docker')
$ErrorActionPreference='Stop'
if($DockerCommand -eq 'docker' -and -not (Get-Command docker -ErrorAction SilentlyContinue)) {
    $candidate=Join-Path $env:LOCALAPPDATA 'Programs/DockerDesktop/resources/bin/docker.exe'
    if(Test-Path -LiteralPath $candidate){$DockerCommand=$candidate}
}
Push-Location (Split-Path -Parent $PSScriptRoot)
try {
    & $DockerCommand compose up -d --wait postgres redis kafka minio
    if($LASTEXITCODE -ne 0){throw 'Infrastructure failed health checks'}
    foreach($service in @('kafka-init','minio-init')) {
        & $DockerCommand compose run --rm --no-deps $service
        if($LASTEXITCODE -ne 0){throw "Initialization failed: $service"}
    }
    & $DockerCommand compose ps
} finally {Pop-Location}
