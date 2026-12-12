#requires -Version 5.1
<#
V5.2.3 MTP Bridge - prototype for Windows 10/11
Transfers ONLY V523_sync_*.json files through the Windows Shell MTP namespace.
It does not scan the phone, enumerate personal folders, or alter the installed desktop system.
Run from a normal PowerShell window. MTP must be enabled on the phone.
#>
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Windows.Forms

function Get-FolderItems($folder) {
    @($folder.Items())
}
function Select-FromList([string]$title, [object[]]$items, [scriptblock]$label) {
    if (-not $items -or $items.Count -eq 0) { throw "لا توجد عناصر في: $title" }
    Write-Host "`n$title" -ForegroundColor Cyan
    for ($i=0; $i -lt $items.Count; $i++) {
        Write-Host ("[{0}] {1}" -f ($i+1), (& $label $items[$i]))
    }
    while ($true) {
        $raw = Read-Host 'اكتب رقم الاختيار'
        $n = 0
        if ([int]::TryParse($raw, [ref]$n) -and $n -ge 1 -and $n -le $items.Count) { return $items[$n-1] }
        Write-Host 'اختيار غير صحيح.' -ForegroundColor Yellow
    }
}
function Wait-ForMtpItem($folder, [string]$name, [int]$seconds=120) {
    $until = (Get-Date).AddSeconds($seconds)
    do {
        Start-Sleep -Milliseconds 700
        foreach ($item in (Get-FolderItems $folder)) { if ($item.Name -eq $name) { return $item } }
    } while ((Get-Date) -lt $until)
    return $null
}
function Wait-ForStableMtpItem($folder, [string]$name, [int]$seconds=120) {
    $until = (Get-Date).AddSeconds($seconds)
    $lastSize = -2L; $stable = 0; $found = $null
    do {
        Start-Sleep -Milliseconds 900
        $found = @((Get-FolderItems $folder) | Where-Object { $_.Name -eq $name }) | Select-Object -First 1
        if ($found) {
            $size = -1L
            try { $size = [int64]$found.Size } catch { $size = -1L }
            if ($size -ge 0 -and $size -eq $lastSize) { $stable++ } else { $stable = 0 }
            $lastSize = $size
            if ($stable -ge 3) { return $found }
        }
    } while ((Get-Date) -lt $until)
    return $null
}
function Test-V523Bundle([string]$path) {
    if (-not (Test-Path -LiteralPath $path -PathType Leaf)) { throw 'ملف الحزمة غير موجود.' }
    $file = Get-Item -LiteralPath $path
    if ($file.Length -gt 20MB) { throw 'حجم الحزمة يتجاوز 20 ميجابايت.' }
    if ($file.Name -notmatch '^V523_sync_.*\.json$') { throw 'اسم الملف غير مطابق لنمط حزم V5.2.3.' }
    $raw = [IO.File]::ReadAllText($file.FullName, [Text.Encoding]::UTF8)
    try { $envelope = $raw | ConvertFrom-Json -ErrorAction Stop } catch { throw 'ملف JSON غير صالح.' }
    if ($envelope.format -ne 'V523_MTP_SYNC' -or [int]$envelope.version -ne 1) { throw 'صيغة الحزمة أو إصدارها غير مدعوم.' }
    if ($null -eq $envelope.data -or $null -eq $envelope.sha256) { throw 'الحزمة تفتقد بيانات التحقق.' }
    $sha = [Security.Cryptography.SHA256]::Create()
    try {
        $bytes = [Text.Encoding]::UTF8.GetBytes([string]$envelope.data)
        $actual = ([BitConverter]::ToString($sha.ComputeHash($bytes))).Replace('-', '').ToLowerInvariant()
    } finally { $sha.Dispose() }
    if ($actual -ne ([string]$envelope.sha256).ToLowerInvariant()) { throw 'فشل التحقق من SHA-256؛ رُفضت الحزمة.' }
    try { $data = ([string]$envelope.data | ConvertFrom-Json -ErrorAction Stop) } catch { throw 'محتوى البيانات داخل الحزمة غير صالح.' }
    if ($null -eq $data.transactions -or $null -eq $data.passport_transactions) { throw 'الحزمة لا تحتوي جداول النظام المطلوبة.' }
    if (@($data.transactions).Count -gt 100000 -or @($data.passport_transactions).Count -gt 100000) { throw 'عدد السجلات يتجاوز الحد المسموح.' }
    return $true
}
function Wait-ForStableLocalFile([string]$path, [int]$seconds=120) {
    $until = (Get-Date).AddSeconds($seconds)
    $lastLength = -1L; $stable = 0
    do {
        Start-Sleep -Milliseconds 700
        if (Test-Path -LiteralPath $path -PathType Leaf) {
            $length = (Get-Item -LiteralPath $path).Length
            if ($length -gt 0 -and $length -eq $lastLength) { $stable++ } else { $stable = 0 }
            $lastLength = $length
            if ($stable -ge 3) { return $true }
        }
    } while ((Get-Date) -lt $until)
    return $false
}

try {
    $shell = New-Object -ComObject Shell.Application
    $thisPc = $shell.Namespace(17) # This PC; enumerate only its immediate children.
    $devices = @(Get-FolderItems $thisPc | Where-Object { $_.IsFolder })
    $device = Select-FromList 'اختر الهاتف المتصل' $devices { param($x) $x.Name }
    $deviceFolder = $device.GetFolder
    $storages = @(Get-FolderItems $deviceFolder | Where-Object { $_.IsFolder })
    $storage = Select-FromList 'اختر مساحة التخزين المشتركة للهاتف' $storages { param($x) $x.Name }
    $storageFolder = $storage.GetFolder

    $syncItem = @((Get-FolderItems $storageFolder) | Where-Object { $_.Name -eq 'V523_SYNC' -and $_.IsFolder }) | Select-Object -First 1
    if (-not $syncItem) {
        $storageFolder.NewFolder('V523_SYNC') | Out-Null
        Start-Sleep -Seconds 2
        $syncItem = @((Get-FolderItems $storageFolder) | Where-Object { $_.Name -eq 'V523_SYNC' -and $_.IsFolder }) | Select-Object -First 1
    }
    if (-not $syncItem) { throw 'تعذر إنشاء مجلد V523_SYNC. أنشئه يدوياً داخل مساحة التخزين المشتركة ثم أعد التشغيل.' }
    $syncFolder = $syncItem.GetFolder

    Write-Host "`nمجلد التبادل المحدد: $($device.Name)\$($storage.Name)\V523_SYNC" -ForegroundColor Green
    Write-Host '[1] نسخ حزمة من الهاتف إلى الكمبيوتر'
    Write-Host '[2] نسخ حزمة من الكمبيوتر إلى الهاتف'
    $mode = Read-Host 'اختر 1 أو 2'

    if ($mode -eq '1') {
        $phoneFiles = @(Get-FolderItems $syncFolder | Where-Object { -not $_.IsFolder -and $_.Name -match '^V523_sync_.*\.json$' })
        $phoneFile = Select-FromList 'اختر حزمة V5.2.3 من الهاتف' $phoneFiles { param($x) $x.Name }
        $dialog = New-Object System.Windows.Forms.FolderBrowserDialog
        $dialog.Description = 'اختر مجلد حفظ الحزمة على الكمبيوتر'
        if ($dialog.ShowDialog() -ne [System.Windows.Forms.DialogResult]::OK) { throw 'ألغى المستخدم اختيار مجلد الحفظ.' }
        $localPath = Join-Path $dialog.SelectedPath $phoneFile.Name
        if (Test-Path -LiteralPath $localPath) { throw 'يوجد ملف بالاسم نفسه في مجلد الحفظ؛ اختر مجلداً آخر لتجنب الاستبدال.' }
        $destination = $shell.Namespace($dialog.SelectedPath)
        if (-not $destination) { throw 'تعذر فتح مجلد الحفظ.' }
        $destination.CopyHere($phoneFile, 16)
        if (-not (Wait-ForStableLocalFile $localPath 120)) { throw 'لم يكتمل نسخ الملف إلى الكمبيوتر خلال المهلة.' }
        Test-V523Bundle $localPath | Out-Null
        Write-Host 'اكتمل النسخ المحلي واجتازت الحزمة فحص الصيغة وSHA-256.' -ForegroundColor Green
    }
    elseif ($mode -eq '2') {
        $dialog = New-Object System.Windows.Forms.OpenFileDialog
        $dialog.Title = 'اختر حزمة تصدير V5.2.3 فقط'
        $dialog.Filter = 'V5.2.3 sync bundle (*.json)|V523_sync_*.json'
        $dialog.Multiselect = $false
        if ($dialog.ShowDialog() -ne [System.Windows.Forms.DialogResult]::OK) { throw 'ألغى المستخدم اختيار الملف.' }
        Test-V523Bundle $dialog.FileName | Out-Null
        $localFile = Get-Item -LiteralPath $dialog.FileName
        $existing = @((Get-FolderItems $syncFolder) | Where-Object { $_.Name -eq $localFile.Name })
        if ($existing.Count -gt 0) { throw 'يوجد ملف بالاسم نفسه على الهاتف؛ لن يتم استبداله.' }
        $syncFolder.CopyHere($localFile.FullName, 16)
        $remoteItem = Wait-ForStableMtpItem $syncFolder $localFile.Name 120
        if ($remoteItem) {
            if ($remoteItem.Size -gt 0 -and [int64]$remoteItem.Size -ne [int64]$localFile.Length) {
                throw 'ظهر الملف على الهاتف لكن حجمه لا يطابق الملف الأصلي؛ اعتبر النقل غير مكتمل.'
            }
            Write-Host 'ظهر الملف داخل V523_SYNC. تحقق من سلامته داخل التطبيق قبل الاستيراد.' -ForegroundColor Green
        } else {
            throw 'لم يظهر الملف خلال المهلة؛ لا تعتبر النقل ناجحاً.'
        }
    }
    else { throw 'اختيار غير صحيح.' }

    Write-Host "`nمهم: النقل عبر MTP لا يعني دمج البيانات. افتح التطبيق على الهاتف وافحص الحزمة قبل أي استيراد." -ForegroundColor Yellow
}
catch {
    Write-Host ("تعذر إكمال النقل: " + $_.Exception.Message) -ForegroundColor Red
    exit 1
}
