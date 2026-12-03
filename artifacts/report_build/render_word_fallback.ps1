param(
    [Parameter(Mandatory = $true)]
    [string]$InputDocx,
    [Parameter(Mandatory = $true)]
    [string]$OutputDirectory,
    [Parameter(Mandatory = $true)]
    [string]$PdfToPpm
)

$ErrorActionPreference = 'Stop'
$inputPath = [System.IO.Path]::GetFullPath($InputDocx)
$outputPath = [System.IO.Path]::GetFullPath($OutputDirectory)

if (-not (Test-Path -LiteralPath $inputPath -PathType Leaf)) {
    throw "Input DOCX not found: $inputPath"
}

New-Item -ItemType Directory -Path $outputPath -Force | Out-Null
$pdfPath = Join-Path $outputPath 'report.pdf'

$word = $null
$document = $null
try {
    $word = New-Object -ComObject Word.Application
    $word.Visible = $false
    $word.DisplayAlerts = 0
    $document = $word.Documents.Open($inputPath, $false, $true)
    $document.ExportAsFixedFormat($pdfPath, 17)
}
finally {
    if ($null -ne $document) {
        $document.Close(0)
        [void][System.Runtime.InteropServices.Marshal]::FinalReleaseComObject($document)
    }
    if ($null -ne $word) {
        $word.Quit()
        [void][System.Runtime.InteropServices.Marshal]::FinalReleaseComObject($word)
    }
    [GC]::Collect()
    [GC]::WaitForPendingFinalizers()
}

if (-not (Test-Path -LiteralPath $pdfPath -PathType Leaf)) {
    throw "Word did not produce the expected PDF: $pdfPath"
}

& $PdfToPpm -png -r 144 $pdfPath (Join-Path $outputPath 'page')
if ($LASTEXITCODE -ne 0) {
    throw "pdftoppm failed with exit code $LASTEXITCODE"
}

$pages = Get-ChildItem -LiteralPath $outputPath -Filter 'page-*.png' | Sort-Object Name
Write-Output "pdf=$pdfPath"
Write-Output "pages=$($pages.Count)"
