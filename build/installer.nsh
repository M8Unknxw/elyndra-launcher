# La fenêtre d'installation d'Elyndra : une image (outils/installateur.py) et une barre dorée, sans cadre Windows.
# Seulement à la première installation : les mises à jour sont silencieuses.
# « customBanner » est lu par patches/app-builder-lib+*.patch : il remplace la petite fenêtre grise d'electron-builder.

!ifndef BUILD_UNINSTALLER
!include LogicLib.nsh

# Net sur un écran agrandi (125 %, 150 %…) : l'image est mise à la bonne taille par elyndraFenetre
ManifestDPIAware true
InstallColors F0BD38 23283A
InstProgressFlags smooth colored
!define MUI_PAGE_CUSTOMFUNCTION_SHOW elyndraFenetre

!macro customBanner
!macroend

Function elyndraFenetre
  System::Store "S"
  # $R9 : échelle de l'écran (96 = 100 %)
  System::Call 'user32::GetDpiForWindow(p $HWNDPARENT) i.R9'
  ${If} $R9 < 96
    StrCpy $R9 96
  ${EndIf}
  IntOp $R1 620 * $R9
  IntOp $R1 $R1 / 96
  IntOp $R2 380 * $R9
  IntOp $R2 $R2 / 96

  # Décembre et janvier : le village de Noël
  System::Call '*(&i2, &i2, &i2, &i2, &i2, &i2, &i2, &i2) p.R3'
  System::Call 'kernel32::GetLocalTime(p R3)'
  System::Call '*$R3(&i2, &i2.R4)'
  System::Free $R3
  InitPluginsDir
  ${If} $R4 == 12
  ${OrIf} $R4 == 1
    File "/oname=$PLUGINSDIR\elyndra.jpg" "${BUILD_RESOURCES_DIR}\installateur\noel.jpg"
  ${Else}
    File "/oname=$PLUGINSDIR\elyndra.jpg" "${BUILD_RESOURCES_DIR}\installateur\nuit.jpg"
  ${EndIf}

  # Une fenêtre sans cadre, au milieu de l'écran, avec sa place dans la barre des tâches
  System::Call 'user32::GetSystemMetrics(i 0) i.R5'
  System::Call 'user32::GetSystemMetrics(i 1) i.R6'
  IntOp $R5 $R5 - $R1
  IntOp $R5 $R5 / 2
  IntOp $R6 $R6 - $R2
  IntOp $R6 $R6 / 2
  System::Call 'user32::ShowWindow(p $HWNDPARENT, i 0)'
  System::Call 'user32::SetWindowLong(p $HWNDPARENT, i -16, i 0x82080000)'
  System::Call 'user32::SetWindowLong(p $HWNDPARENT, i -20, i 0x00040000)'
  System::Call 'user32::SetWindowPos(p $HWNDPARENT, p 0, i R5, i R6, i R1, i R2, i 0x0024)'
  System::Call 'dwmapi::DwmSetWindowAttribute(p $HWNDPARENT, i 33, *i 2, i 4)'

  # Tout ce que Windows y met d'habitude disparaît, sauf la page et sa barre
  FindWindow $R0 "#32770" "" $HWNDPARENT
  System::Call 'user32::GetWindow(p $HWNDPARENT, i 5) p.R7'
  ${DoWhile} $R7 P<> 0
    ${If} $R7 P<> $R0
      ShowWindow $R7 0
    ${EndIf}
    System::Call 'user32::GetWindow(p R7, i 2) p.R7'
  ${Loop}
  GetDlgItem $R8 $R0 1004
  System::Call 'user32::GetWindow(p R0, i 5) p.R7'
  ${DoWhile} $R7 P<> 0
    ${If} $R7 P<> $R8
      ShowWindow $R7 0
    ${EndIf}
    System::Call 'user32::GetWindow(p R7, i 2) p.R7'
  ${Loop}
  System::Call 'user32::SetWindowPos(p R0, p 0, i 0, i 0, i R1, i R2, i 0x0004)'

  # L'image, réduite à la taille de la fenêtre
  System::Call '*(i 1, p 0, i 0, i 0) p.R3'
  System::Call 'gdiplus::GdiplusStartup(*p.r5, p R3, p 0)'
  System::Free $R3
  System::Call 'gdiplus::GdipCreateBitmapFromFile(w "$PLUGINSDIR\elyndra.jpg", *p.r6) i.r9'
  System::Call 'gdiplus::GdipGetImageThumbnail(p r6, i R1, i R2, *p.r7, p 0, p 0) i.r9'
  System::Call 'gdiplus::GdipCreateHBITMAPFromBitmap(p r7, *p.r8, i 0) i.r9'
  System::Call 'gdiplus::GdipDisposeImage(p r7)'
  System::Call 'gdiplus::GdipDisposeImage(p r6)'
  # STATIC, 0x5400000E : enfant visible, ne peint pas sur la barre, contient une image
  System::Call 'user32::CreateWindowEx(i 0, t "STATIC", t "", i 0x5400000E, i 0, i 0, i R1, i R2, p R0, p 0, p 0, p 0) p.r9'
  SendMessage $9 0x0172 0 $8
  System::Call 'user32::SetWindowPos(p r9, p 1, i 0, i 0, i 0, i 0, i 0x0013)'

  # La barre : 32 points de marge, 24 du bas, 10 de haut
  System::Call 'uxtheme::SetWindowTheme(p R8, w " ", w " ")'
  System::Call 'user32::GetWindowLong(p R8, i -16) i.r4'
  IntOp $4 $4 & 0xFF7FFFFF
  IntOp $4 $4 | 0x04000001
  System::Call 'user32::SetWindowLong(p R8, i -16, i r4)'
  System::Call 'user32::SetWindowLong(p R8, i -20, i 0)'
  IntOp $0 32 * $R9
  IntOp $0 $0 / 96
  IntOp $1 24 * $R9
  IntOp $1 $1 / 96
  IntOp $2 10 * $R9
  IntOp $2 $2 / 96
  IntOp $3 $R2 - $1
  IntOp $3 $3 - $2
  IntOp $1 $0 * 2
  IntOp $1 $R1 - $1
  System::Call 'user32::SetWindowPos(p R8, p 0, i r0, i r3, i r1, i r2, i 0x0020)'
  SendMessage $R8 0x0409 0 0x0038BDF0
  SendMessage $R8 0x2001 0 0x003A2823

  SendMessage $HWNDPARENT 0x000C 0 "STR:Installation d'Elyndra"
  System::Call 'user32::ShowWindow(p $HWNDPARENT, i 5)'
  System::Call 'user32::SetForegroundWindow(p $HWNDPARENT)'
  System::Store "L"
FunctionEnd
!endif
