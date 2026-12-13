param([string]$ProjectRoot = (Split-Path $PSScriptRoot -Parent))
$ErrorActionPreference = 'Stop'
function Read-Strings([string]$Directory) {
    $result = @{}
    foreach ($file in Get-ChildItem -LiteralPath $Directory -Filter '*.xml') {
        [xml]$xml = Get-Content -LiteralPath $file.FullName -Raw -Encoding utf8
        foreach ($item in $xml.SelectNodes('/resources/string')) {
            if ($item.GetAttribute('translatable') -eq 'false') { continue }
            $key = $item.GetAttribute('name')
            if ($result.ContainsKey($key)) { throw "Duplicate string $key in $Directory" }
            if ($item.InnerText -cmatch 'QShortcut|\uFFFD') {
                throw "Unexpected translation artifact in $key in $Directory"
            }
            $result[$key] = $item.InnerText.Trim('"')
        }
    }
    return $result
}
$resources = Join-Path $ProjectRoot 'app/src/main/res'
$english = Read-Strings (Join-Path $resources 'values')
# Keep both test durations and radio abbreviations intact in every locale.
$requiredText = @{
    wheel_field_start = @('60')
    wheel_field_help = @('60')
    steering_test_start = @('30')
    steering_test_instructions = @('30')
    af_title = @('AF')
    settings_radio_text = @('RDS')
    settings_sensitivity_requirement = @('LOCAL', 'DX')
}
$distinctLabels = @{
    settings_toggle_on = 'settings_toggle_off'
    settings_local = 'settings_dx'
    content_add_favorite = 'content_remove_favorite'
    content_seek_down = 'content_seek_up'
    tuning_automatic = 'tuning_manual'
    content_previous_station = 'content_next_station'
    support_log_saved = 'support_log_save_failed'
}
$languageSource = Get-Content -Raw -Encoding utf8 -LiteralPath (Join-Path $ProjectRoot 'app/src/main/java/fi/radioplus/app/AppLanguage.java')
$codes = [regex]::Match($languageSource, '(?s)String\[\] CODES\s*=\s*\{([^}]+)\}').Groups[1].Value
$locales = @([regex]::Matches($codes, '"([^"]+)"') | ForEach-Object { $_.Groups[1].Value })
if ($locales.Count -ne 40 -or ($locales | Sort-Object -Unique).Count -ne 40) { throw 'Expected 40 distinct UI languages' }
$qualifiers = @{ 'sr-Latn' = 'b+sr+Latn'; 'id' = 'in'; 'he' = 'iw'; 'fil' = 'b+fil' }
foreach ($language in $locales) {
    $locale = if ($qualifiers.ContainsKey($language)) { $qualifiers[$language] } else { $language }
    $localized = if ($language -eq 'en') { $english } else { Read-Strings (Join-Path $resources "values-$locale") }
    foreach ($key in $requiredText.Keys) {
        foreach ($token in $requiredText[$key]) {
            if ($localized[$key] -cnotmatch "(?<!\d)$token(?!\d)") { throw "$locale missing $token in $key" }
        }
    }
    foreach ($key in $distinctLabels.Keys) {
        $other = $distinctLabels[$key]
        if ($localized[$key] -eq $localized[$other]) { throw "$locale identical labels for $key and $other" }
    }
    foreach ($key in $localized.Keys) {
        if (-not $english.ContainsKey($key)) { throw "$locale unexpected key $key" }
    }
    foreach ($key in $english.Keys) {
        if (-not $localized.ContainsKey($key)) { throw "$locale missing $key" }
        if ([string]::IsNullOrWhiteSpace($localized[$key])) { throw "$locale empty $key" }
        foreach ($edge in @('^ +', ' +$')) {
            if ([regex]::Match($english[$key], $edge).Value -cne [regex]::Match($localized[$key], $edge).Value) {
                throw "$locale whitespace differs for $key"
            }
        }
        $expected = @([regex]::Matches($english[$key], '%(?:[0-9]+\$)?[ds]') | ForEach-Object Value) -join '|'
        $actual = @([regex]::Matches($localized[$key], '%(?:[0-9]+\$)?[ds]') | ForEach-Object Value) -join '|'
        if ($expected -cne $actual) { throw "$locale placeholders differ: $key" }
    }
    Write-Output "$locale : $($english.Count) keys covered, placeholders match"
}
# AppLanguage.text uses the inline English and Finnish strings directly.
# Check that edits to either resource also reach the text shown at runtime.
$finnish = Read-Strings (Join-Path $resources 'values-fi')
$catalogue = Get-Content -Raw -Encoding utf8 -LiteralPath (Join-Path $ProjectRoot 'app/src/main/java/fi/radioplus/app/TranslationCatalog.java')
$known = [System.Collections.Generic.Dictionary[string,string]]::new([StringComparer]::Ordinal)
foreach ($m in [regex]::Matches($catalogue, 'ids\.put\(("(?:\\.|[^"\\])*"),\s*R\.string\.(\w+)\)')) {
    $text = ConvertFrom-Json $m.Groups[1].Value
    $key = $m.Groups[2].Value
    if ($english[$key] -cne $text) { throw "English resource differs from TranslationCatalog for $key" }
    $known.Add($text, $key)
}
$literal = '"(?:\\.|[^"\\])*"'
$expression = $literal + '(?:\s*\+\s*' + $literal + ')*'
$pattern = '(?:\btr\(|AppLanguage\.text\(\s*\w+\s*,|(?<!\.)\btext\(context,)\s*(' + $expression + ')\s*,\s*(' + $expression + ')\s*\)'
foreach ($file in Get-ChildItem (Join-Path $ProjectRoot 'app/src/main/java') -Recurse -Filter '*.java') {
    foreach ($m in [regex]::Matches((Get-Content -Raw -Encoding utf8 $file.FullName), $pattern)) {
        $parts = [regex]::Matches($m.Groups[2].Value, $literal)
        $text = ($parts | ForEach-Object { ConvertFrom-Json $_.Value }) -join ''
        if (-not $known.ContainsKey($text)) { throw "Uncatalogued text in $($file.Name): $text" }
        $key = $known[$text]
        $parts = [regex]::Matches($m.Groups[1].Value, $literal)
        $fiText = ($parts | ForEach-Object { ConvertFrom-Json $_.Value }) -join ''
        if ($finnish[$key] -cne $fiText) { throw "Finnish resource differs from $($file.Name) for $key" }
    }
}
Write-Output "All $($known.Count) bilingual messages have resource entries."
