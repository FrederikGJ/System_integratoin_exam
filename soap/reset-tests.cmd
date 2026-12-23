@echo off

REM Nulstiller lokale SOAP-testdata paa alle tre shards
for %%S in (0 1 2) do (
    echo Resetting shard %%S...

    docker exec -i auction-shard-%%S psql -v ON_ERROR_STOP=1 -U auction -d auction_shard_%%S < "%~dp0src\test\reset_test_data.sql"

    if errorlevel 1 (
        echo Reset failed!
        pause
        exit /b 1
    )
)

echo.
echo SOAP test data reset successfully!
pause