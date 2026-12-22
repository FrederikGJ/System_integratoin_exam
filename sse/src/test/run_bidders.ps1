# Fire budgivere byder på skift på en auktion over gRPC, så tilskuere kan se budene komme live.
# Kræver grpcurl og et kørende gRPC-API. Stop med Ctrl+C.
param(
    [long]$AuctionId = 1,
    [int]$SecondsBetweenBids = 5,
    [string]$GrpcAddress = 'localhost:8084'
)

# Sørger for, at æ, ø og å bliver vist rigtigt
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

$bidders = @(
    @{ Id = 1; Name = 'anna' },
    @{ Id = 2; Name = 'bo' },
    @{ Id = 3; Name = 'clara' },
    @{ Id = 4; Name = 'david' }
)

# Kalder en metode i gRPC-API'et og returnerer svaret som tekst. Stopper scriptet, hvis kaldet fejler
function Invoke-BiddingMethod([string]$MethodName, [string[]]$Messages) {
    $response = $Messages | grpcurl -plaintext -d '@' $GrpcAddress "auction.BiddingService/$MethodName"
    if ($LASTEXITCODE -ne 0) {
        Write-Host "Kaldet fejlede. Kører gRPC-API'et på $GrpcAddress, og findes auktion ${AuctionId}?" -ForegroundColor Red
        exit 1
    }
    return $response -join "`n"
}

# Finder et tilfældigt gyldigt bud: det mindste tilladte plus op til tre ekstra forhøjelser
function Get-NextBidAmount {
    $auction = (Invoke-BiddingMethod 'GetAuction' "{`"auction_id`": $AuctionId}" | ConvertFrom-Json).auction
    $extraIncrements = Get-Random -Minimum 0 -Maximum 4
    return [long]$auction.minimum_next_bid + $extraIncrements * [long]$auction.minimum_increment
}

# Lader en budgiver joine auktionen og byde. Returnerer fejlkoden, eller ingenting, hvis buddet blev accepteret
function Send-Bid([hashtable]$Bidder, [long]$Amount) {
    $joinMessage = "{`"request_id`": `"join`", `"join_auction`": {`"auction_id`": $AuctionId, `"bidder_id`": $($Bidder.Id)}}"
    $bidMessage = "{`"request_id`": `"bid`", `"place_bid`": {`"amount`": $Amount}}"
    $response = Invoke-BiddingMethod 'BidStream' @($joinMessage, $bidMessage)
    if ($response -match '"code": "(\w+)"') {
        return $Matches[1]
    }
}

Write-Host "Fire budgivere byder på auktion $AuctionId hvert $SecondsBetweenBids. sekund. Stop med Ctrl+C."
$turnNumber = 0
while ($true) {
    $bidder = $bidders[$turnNumber % $bidders.Count]
    $amount = Get-NextBidAmount
    $errorCode = Send-Bid $bidder $amount
    $time = Get-Date -Format 'HH:mm:ss'
    if ($errorCode) {
        Write-Host "$time  $($bidder.Name) blev afvist: $errorCode" -ForegroundColor Yellow
    } else {
        Write-Host "$time  $($bidder.Name) bød $($amount / 100) kr."
    }
    if ($errorCode -eq 'AUCTION_NOT_OPEN') {
        break
    }
    $turnNumber++
    Start-Sleep -Seconds $SecondsBetweenBids
}
