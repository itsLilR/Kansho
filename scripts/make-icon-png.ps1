# Kansho: renders the launcher icon PNGs (legacy icon + foreground used by notifications)
# from the same shapes as res/drawable/ic_launcher_foreground_kansho.xml.
# Usage: .\scripts\make-icon-png.ps1
Add-Type -AssemblyName System.Drawing
$res = Join-Path (Split-Path $PSScriptRoot -Parent) 'app\src\main\res'
$dens = @{ mdpi = 1; hdpi = 1.5; xhdpi = 2; xxhdpi = 3; xxxhdpi = 4 }

function Draw-Eye([Drawing.Graphics]$g, [float]$s, [float]$off) {
    # Shapes are in a 108x108 viewport; $s scales, $off shifts (legacy icon crops the edges).
    $P = { param($x, $y) [Drawing.PointF]::new(($x - $off) * $s, ($y - $off) * $s) }
    $eye = [Drawing.Drawing2D.GraphicsPath]::new()
    $eye.AddBezier((& $P 24 54), (& $P 44 32.67), (& $P 64 32.67), (& $P 84 54))
    $eye.AddBezier((& $P 84 54), (& $P 64 75.33), (& $P 44 75.33), (& $P 24 54))
    $g.FillPath([Drawing.SolidBrush]::new([Drawing.Color]::FromArgb(0xFF, 0xFF, 0x7A, 0x59)), $eye)
    $c = & $P 39 39
    $g.FillEllipse([Drawing.SolidBrush]::new([Drawing.Color]::FromArgb(0xFF, 0x1B, 0x1B, 0x3A)), $c.X, $c.Y, 30 * $s, 30 * $s)
    $g.FillPolygon([Drawing.Brushes]::White, [Drawing.PointF[]]@((& $P 49 46), (& $P 63 54), (& $P 49 62)))
}

foreach ($d in $dens.Keys) {
    $k = $dens[$d]
    # Adaptive foreground: 108dp, transparent background.
    $n = [int](108 * $k)
    $bmp = [Drawing.Bitmap]::new($n, $n); $g = [Drawing.Graphics]::FromImage($bmp)
    $g.SmoothingMode = 'AntiAlias'; $g.Clear([Drawing.Color]::Transparent)
    Draw-Eye $g ($n / 108) 0
    $bmp.Save((Join-Path $res "mipmap-$d\ic_launcher_foreground.png"), [Drawing.Imaging.ImageFormat]::Png); $g.Dispose(); $bmp.Dispose()

    # Legacy icon: 48dp rounded square showing the central 72dp of the viewport.
    $n = [int](48 * $k)
    $bmp = [Drawing.Bitmap]::new($n, $n); $g = [Drawing.Graphics]::FromImage($bmp)
    $g.SmoothingMode = 'AntiAlias'; $g.Clear([Drawing.Color]::Transparent)
    $r = $n * 0.22; $rr = [Drawing.Drawing2D.GraphicsPath]::new()
    $rr.AddArc(0, 0, 2 * $r, 2 * $r, 180, 90); $rr.AddArc($n - 2 * $r - 1, 0, 2 * $r, 2 * $r, 270, 90)
    $rr.AddArc($n - 2 * $r - 1, $n - 2 * $r - 1, 2 * $r, 2 * $r, 0, 90); $rr.AddArc(0, $n - 2 * $r - 1, 2 * $r, 2 * $r, 90, 90); $rr.CloseFigure()
    $g.FillPath([Drawing.SolidBrush]::new([Drawing.Color]::FromArgb(0xFF, 0x1B, 0x1B, 0x3A)), $rr)
    Draw-Eye $g ($n / 72) 18
    $bmp.Save((Join-Path $res "mipmap-$d\ic_launcher.png"), [Drawing.Imaging.ImageFormat]::Png); $g.Dispose(); $bmp.Dispose()
}
# Android TV banners (320x180 dp-px at xhdpi): eye + "Kanshō" per icon variant.
$banners = @{
    'ic_banner'           = @('#1B1B3A', '#FF7A59', '#1B1B3A', '#FFFFFF')
    'ic_banner_anikun_1'  = @('#2A1B2E', '#FF8FB1', '#2A1B2E', '#FFFFFF')
    'ic_banner_anikun_2'  = @('#1E2A1E', '#9BCB6B', '#1E2A1E', '#FFFFFF')
    'ic_banner_anikun_3'  = @('#0F2A3A', '#4FC3F7', '#0F2A3A', '#FFFFFF')
    'ic_banner_onigiri'   = @('#F5EFE6', '#FF7A59', '#1B1B3A', '#1B1B3A')
}
foreach ($d in 'xhdpi', 'xxhdpi', 'xxxhdpi') {
    $k = $dens[$d] / 2
    foreach ($name in $banners.Keys) {
        $c = $banners[$name] | ForEach-Object { [Drawing.ColorTranslator]::FromHtml($_) }
        $w = [int](320 * $k); $h = [int](180 * $k)
        $bmp = [Drawing.Bitmap]::new($w, $h); $g = [Drawing.Graphics]::FromImage($bmp)
        $g.SmoothingMode = 'AntiAlias'; $g.TextRenderingHint = 'AntiAliasGridFit'; $g.Clear($c[0])
        $s = $h / 108; $ox = 10 * $k
        $P = { param($x, $y) [Drawing.PointF]::new($ox + $x * $s, $y * $s) }
        $eye = [Drawing.Drawing2D.GraphicsPath]::new()
        $eye.AddBezier((& $P 24 54), (& $P 44 32.67), (& $P 64 32.67), (& $P 84 54))
        $eye.AddBezier((& $P 84 54), (& $P 64 75.33), (& $P 44 75.33), (& $P 24 54))
        $g.FillPath([Drawing.SolidBrush]::new($c[1]), $eye)
        $cc = & $P 39 39; $g.FillEllipse([Drawing.SolidBrush]::new($c[2]), $cc.X, $cc.Y, 30 * $s, 30 * $s)
        $g.FillPolygon([Drawing.Brushes]::White, [Drawing.PointF[]]@((& $P 49 46), (& $P 63 54), (& $P 49 62)))
        $font = [Drawing.Font]::new('Segoe UI Semibold', [float](30 * $k), [Drawing.GraphicsUnit]::Pixel)
        $sf = [Drawing.StringFormat]::new(); $sf.LineAlignment = 'Center'
        $g.DrawString("Kansh$([char]0x14D)", $font, [Drawing.SolidBrush]::new($c[3]), [Drawing.RectangleF]::new((& $P 90 0).X, 0, $w, $h), $sf)
        $bmp.Save((Join-Path $res "mipmap-$d\$name.png"), [Drawing.Imaging.ImageFormat]::Png); $g.Dispose(); $bmp.Dispose()
    }
}
Write-Host 'Icon PNGs written.'
