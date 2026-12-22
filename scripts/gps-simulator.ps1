param(
    [Parameter(Mandatory)][Guid]$TripId,
    [string]$DriverToken = $env:DRIVER_TOKEN,
    [string]$BaseUrl = 'http://127.0.0.1:8080',
    [ValidateRange(0,10000)][int]$DelayMs = 250
)
$ErrorActionPreference = 'Stop'
if ([string]::IsNullOrWhiteSpace($DriverToken)) { throw 'Provide -DriverToken or set DRIVER_TOKEN for the currently assigned driver.' }
$endpoint = $BaseUrl.TrimEnd('/') + "/api/v1/trips/$TripId"
$headers = @{ Authorization = "Bearer $DriverToken" }
# Historical 63-province boundaries are intentionally used, matching VN_GBOPEN_LEGACY63.
$route = @(
    @{ Name='Đà Lạt / Lâm Đồng'; Lat=11.9404; Lon=108.4583 },
    @{ Name='Lâm Đồng'; Lat=11.9420; Lon=108.4600 },
    @{ Name='Nhiễu một mẫu Đồng Nai'; Lat=10.9515; Lon=106.8680 },
    @{ Name='Trở lại Lâm Đồng, hủy candidate'; Lat=11.9430; Lon=108.4590 },
    @{ Name='Biên Hòa / Đồng Nai 1'; Lat=10.9515; Lon=106.8680 },
    @{ Name='Biên Hòa / Đồng Nai 2'; Lat=10.9530; Lon=106.8700 },
    @{ Name='Thủ Đức / TP.HCM 1'; Lat=10.8509; Lon=106.7600 },
    @{ Name='Thủ Đức / TP.HCM 2'; Lat=10.8490; Lon=106.7610 }
)
$baseTime = [DateTimeOffset]::UtcNow.AddSeconds(-30)
$samples = @()
for ($i=0; $i -lt $route.Count; $i++) {
    $sample = [ordered]@{ sampleId=[Guid]::NewGuid().ToString(); latitude=$route[$i].Lat; longitude=$route[$i].Lon; accuracyMeters=15; occurredAt=$baseTime.AddSeconds($i*2).ToString('o') }
    $samples += $sample
    Invoke-RestMethod -Uri "$endpoint/gps" -Method Post -Headers $headers -ContentType 'application/json' -Body ($sample | ConvertTo-Json -Depth 5) -MaximumRedirection 0 | Out-Null
    Write-Host ("Đã gửi: " + $route[$i].Name)
    if ($DelayMs -gt 0) { Start-Sleep -Milliseconds $DelayMs }
}
# Replay the same IDs, then a previously unseen offline point older than the latest sample.
$offline = @($samples[0], $samples[1], [ordered]@{ sampleId=[Guid]::NewGuid().ToString(); latitude=11.9410; longitude=108.4590; accuracyMeters=20; occurredAt=$baseTime.AddSeconds(1).ToString('o') })
Invoke-RestMethod -Uri "$endpoint/gps" -Method Post -Headers $headers -ContentType 'application/json' -Body (ConvertTo-Json -InputObject $offline -Depth 5) -MaximumRedirection 0 | Out-Null
$latest = $null
for ($attempt=0; $attempt -lt 30; $attempt++) {
    try { $latest = Invoke-RestMethod -Uri "$endpoint/latest-position" -Headers $headers -MaximumRedirection 0 } catch { $latest = $null }
    if ($latest -and $latest.sampleId -eq $samples[-1].sampleId) { break }
    Start-Sleep -Milliseconds 250
}
if (-not $latest -or $latest.sampleId -ne $samples[-1].sampleId) { throw 'Worker has not reached the expected final sample; inspect Kafka/Redis and retry the latest-position request.' }
[pscustomobject]@{ TripId=$TripId; UniqueSamples=9; ReplayedSamples=2; LatestSampleId=$latest.sampleId; LatestAreaCode=$latest.areaCode; OfflineDidNotRewind=$true }
