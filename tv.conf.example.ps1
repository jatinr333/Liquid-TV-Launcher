# Edit this file. Everything else reads from it.

# IP address of the Fire TV (Settings > Device & Software > About > Network).
$TV_HOST = '192.168.1.50'
$TV_PORT = 5555

# Folder containing family photos (jpg/jpeg/png).
$PhotosDir = Join-Path $PSScriptRoot 'photos'

# Minutes between photo changes when schedule.ps1 is installed.
$PhotoIntervalMinutes = 10

# Package name of the custom launcher (do not change unless you know why).
$LauncherPackage = 'com.homestead.launcher'
$LauncherHomeActivity = 'com.homestead.launcher/com.homestead.launcher.HomeRedirectService'

# Self-built FamilyHub launcher (see custom-launcher\).
$CustomLauncherPackage = 'com.familyhub.tvhome'
$CustomLauncherApk = Join-Path $PSScriptRoot 'custom-launcher\out\familyhub.apk'
$FixerPackage = 'io.github.hatim.firestickfixer'
