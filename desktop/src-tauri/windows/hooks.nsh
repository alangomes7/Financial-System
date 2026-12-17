!macro NSIS_HOOK_POSTUNINSTALL
    IfSilent done_data_check
    IfFileExists "$LOCALAPPDATA\br.com.financial.desktop\*.*" 0 done_data_check

    MessageBox MB_YESNO|MB_ICONQUESTION|MB_DEFBUTTON2 \
        "Your Financial System local database, settings, and backups were preserved at:$\r$\n$LOCALAPPDATA\br.com.financial.desktop$\r$\n$\r$\nDo you want to permanently delete all local business data and backups?" \
        IDYES remove_user_data IDNO done_data_check

    remove_user_data:
        RMDir /r "$LOCALAPPDATA\br.com.financial.desktop"

    done_data_check:
!macroend
