# Keep stable codes readable by installed clients, including releases before 1.6.1.
function Get-AnautomatVersionCode([string]$Version) {
    if ($Version -cnotmatch '\A(0|[1-9][0-9]{0,2})\.(0|[1-9][0-9]{0,2})\.(0|[1-9][0-9]{0,2})(?:-beta\.([1-9][0-9]?))?\z') {
        throw 'Expected MAJOR.MINOR.PATCH or MAJOR.MINOR.0-beta.N'
    }
    $patch = [int]$Matches[3]
    $code = [int]$Matches[1]*1000000 + [int]$Matches[2]*1000 + $patch
    if ($code -eq 0 -or $patch -gt 900) { throw 'Reserved version code' }
    if (!$Matches[4]) { return $code }
    if ($patch -ne 0) { throw 'Betas require patch zero' }
    return $code - 100 + [int]$Matches[4]
}
