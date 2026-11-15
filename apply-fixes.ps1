$ErrorActionPreference = "Stop"

$projectRoot = $PSScriptRoot
$frontend = Join-Path $projectRoot "frontend"

function Replace-Once {
	param(
		[string]$Path,
		[string]$Old,
		[string]$New
	)

	$content = Get-Content $Path -Raw

	if ($content.Contains($New)) {
		return
	}

	if (-not $content.Contains($Old)) {
		throw "Expected text was not found in $Path"
	}

	$content = $content.Replace($Old, $New)
	Set-Content -Path $Path -Value $content -Encoding UTF8
}

$pages = @(
	"pages\journal-entry.html",
	"pages\journal-detail.html",
	"pages\adjusting-entry.html",
	"pages\ledger.html",
	"pages\report-ledger.html"
)

foreach ($page in $pages) {
	$path = Join-Path $frontend $page
	Replace-Once $path '<link rel="stylesheet" href="../css/journal.css">' '<link rel="stylesheet" href="../css/journal.css">' + "`r`n`t`t<link rel=`"stylesheet`" href=`"../css/accounting-tables.css`">"
}

Replace-Once (Join-Path $frontend "pages\journal-entry.html") '<table class="table">' '<table class="table accounting-journal-table">'
Replace-Once (Join-Path $frontend "pages\journal-detail.html") '<table class="table">' '<table class="table accounting-journal-table">'
Replace-Once (Join-Path $frontend "pages\adjusting-entry.html") '<table class="table">' '<table class="table accounting-journal-table">'
Replace-Once (Join-Path $frontend "pages\ledger.html") '<table class="table">' '<table class="table accounting-ledger-table">'
Replace-Once (Join-Path $frontend "pages\report-ledger.html") '<table class="table"><thead><tr><th>Date</th>' '<table class="table accounting-ledger-report-table"><thead><tr><th>Date</th>'

$reportsPath = Join-Path $frontend "pages\reports.html"
$reports = Get-Content $reportsPath -Raw
$reports = $reports.Replace('class="btn btn-secondary" href="journals.html"', 'class="btn btn-primary" href="journals.html"')
$reports = $reports.Replace('class="btn btn-secondary" href="report-ledger.html"', 'class="btn btn-primary" href="report-ledger.html"')
$reports = $reports.Replace('class="btn btn-secondary" href="report-accounts.html"', 'class="btn btn-primary" href="report-accounts.html"')
$reports = $reports.Replace('class="btn btn-secondary" href="event-logs.html"', 'class="btn btn-primary" href="event-logs.html"')
$reports = $reports.Replace('class="btn btn-secondary" href="report-users.html"', 'class="btn btn-primary" href="report-users.html"')
Set-Content -Path $reportsPath -Value $reports -Encoding UTF8

Write-Host "Applied accounting alignment and Reports button fixes."
