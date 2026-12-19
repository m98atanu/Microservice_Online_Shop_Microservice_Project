# Start Kafka before running this script. Expected default Kafka address: localhost:9092.
# After every backend service starts successfully, start Angular in another terminal:
#   cd angular-client
#   npm start

$ErrorActionPreference = 'Stop'
$workspaceRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path

# Change this local database URL if your MySQL schema or host differs.
$env:DB_URL = 'jdbc:mysql://localhost:3306/online_retail_store'
$env:DB_USERNAME = 'atanu'
$env:DB_PASSWORD = '1234'

# Local Gmail App Password from api-gateway/src/main/resources/application.properties.
$env:MAIL_PASSWORD = 'hwsbynyqkkzzeivu'

$env:MAIL_HOST = 'smtp.gmail.com'
$env:MAIL_PORT = '587'
$env:MAIL_USERNAME = 'atanumaitymsd1998@gmail.com'
$env:MAIL_SMTP_AUTH = 'true'
$env:MAIL_SMTP_STARTTLS = 'true'
$env:ADMIN_APPROVAL_EMAIL = 'm98.atanu@gmail.com'
$env:ADMIN_APPROVAL_BASE_URL = 'http://localhost:4200/'
$env:KAFKA_BOOTSTRAP_SERVERS = 'localhost:9092'
$env:EUREKA_URL = 'http://localhost:8761/eureka/'
function Test-TcpPort([string] $ComputerName, [int] $Port) {
    $client = [System.Net.Sockets.TcpClient]::new()
    try {
        $pending = $client.BeginConnect($ComputerName, $Port, $null, $null)
        if (-not $pending.AsyncWaitHandle.WaitOne(800)) { return $false }
        $client.EndConnect($pending)
        return $true
    } catch { return $false }
    finally { $client.Dispose() }
}

function Wait-ForServicePort([string] $Name, [int] $Port, $Launcher, [string] $LogPath) {
    $deadline = (Get-Date).AddMinutes(5)
    while ((Get-Date) -lt $deadline) {
        if (Test-TcpPort 'localhost' $Port) {
            Write-Host "$Name is listening on port $Port."
            return
        }
        if ($Launcher.HasExited) {
            $logTail = if (Test-Path $LogPath) { (Get-Content $LogPath -Tail 30) -join "`n" } else { '(no service log yet)' }
            throw "$Name stopped before port $Port opened. Check $LogPath`n$logTail"
        }
        Start-Sleep -Seconds 2
    }
    throw "$Name did not open port $Port within five minutes. Check $LogPath"
}

if (-not (Test-TcpPort 'localhost' 9092)) {
    throw 'Kafka is not accepting connections on localhost:9092. Start Kafka first, then run this script.'
}

$services = @(
    @{ Name = 'Eureka'; Directory = 'eureka-server'; Port = 8761 },
    @{ Name = 'Product service'; Directory = 'product-service'; Port = 3000 },
    @{ Name = 'Inventory service'; Directory = 'inventory-service'; Port = 4000 },
    @{ Name = 'Customer service'; Directory = 'customer-service'; Port = 1000 },
    @{ Name = 'Cart service'; Directory = 'cart-service'; Port = 2000 },
    @{ Name = 'Order service'; Directory = 'order-service'; Port = 5000 },
    @{ Name = 'Payment service'; Directory = 'payment-service'; Port = 8080 },
    @{ Name = 'Shopping service'; Directory = 'shopping-service'; Port = 8000 },
    @{ Name = 'API Gateway'; Directory = 'api-gateway'; Port = 9000 }
)

foreach ($service in $services) {
    if (Test-TcpPort 'localhost' $service.Port) {
        throw "Port $($service.Port) for $($service.Name) is already in use. Stop the existing process before running this script."
    }
}

$running = @()
foreach ($service in $services) {
    $servicePath = Join-Path $workspaceRoot $service.Directory
    $logDirectory = Join-Path $servicePath 'logs'
    New-Item -ItemType Directory -Force -Path $logDirectory | Out-Null
    $logPath = Join-Path $logDirectory 'launcher-console.log'

    $command = "Set-Location -LiteralPath '$servicePath'; & '.\mvnw.cmd' spring-boot:run *>> '$logPath'"
    $encodedCommand = [Convert]::ToBase64String([Text.Encoding]::Unicode.GetBytes($command))
    $launcher = Start-Process -FilePath 'powershell.exe' `
        -ArgumentList @('-NoProfile', '-ExecutionPolicy', 'Bypass', '-EncodedCommand', $encodedCommand) `
        -WindowStyle Hidden -PassThru

    Write-Host "Starting $($service.Name)... Logs: $logPath"
    Wait-ForServicePort $service.Name $service.Port $launcher $logPath
    $running += [pscustomobject]@{ Name = $service.Name; Port = $service.Port; LauncherPid = $launcher.Id; Log = $logPath }

    if ($service.Directory -eq 'eureka-server') {
        Start-Sleep -Seconds 8
    }
}

Write-Host ''
Write-Host 'Backend services are listening:'
$running | Format-Table -AutoSize
Write-Host 'Next, in a separate terminal, run: cd angular-client; npm start'
Write-Host 'To stop services, close their hidden PowerShell launcher processes or stop their Java processes.'
