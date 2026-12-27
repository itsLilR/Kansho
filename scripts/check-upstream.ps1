# Shows what Anikku has added since the last merge and whether it would merge cleanly.
# Changes nothing in your files. Run from the repository folder:
#   powershell -NoProfile -ExecutionPolicy Bypass -File scripts/check-upstream.ps1
Set-Location (Split-Path $PSScriptRoot -Parent)

git fetch --quiet upstream
if ($LASTEXITCODE -ne 0) { Write-Host 'Could not reach Anikku (the "upstream" remote).'; exit 1 }

$new = @(git log --oneline 'HEAD..upstream/master')
if ($new.Count -eq 0) { Write-Host 'Nothing new from Anikku.'; exit 0 }
Write-Host "$($new.Count) new commits from Anikku:"
$new | ForEach-Object { Write-Host "  $_" }

# A trial merge in memory: the first line of output is the result, then the conflicting files.
$trial = @(git merge-tree --write-tree --name-only --no-messages HEAD upstream/master)
$conflicts = @($trial | Select-Object -Skip 1 | Where-Object { $_ })
if ($conflicts.Count -eq 0) {
    Write-Host "`nThey merge without conflicts."
} else {
    Write-Host "`nFiles that need fixing by hand ($($conflicts.Count)):"
    $conflicts | ForEach-Object { Write-Host "  $_" }
}

if (git diff --name-only 'HEAD...upstream/master' | Select-String 'mihon/core/migration') {
    Write-Host "`nAnikku added or changed a migration: check its number (docs/updating-from-anikku.md)."
}
