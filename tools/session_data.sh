#!/bin/bash
# A contact and a text message for the search sources of tools/session.py, on a rooted emulator: session_data.sh serial
A="adb -s $1"
$A shell 'content query --uri content://com.android.contacts/data --projection data1' | grep -q Ann || $A shell 'content insert --uri content://com.android.contacts/raw_contacts --bind account_type:n: --bind account_name:n:; content insert --uri content://com.android.contacts/data --bind raw_contact_id:i:1 --bind mimetype:s:vnd.android.cursor.item/name --bind data1:s:"Ann Marlow"'
$A shell 'appops set com.android.shell WRITE_SMS allow; appops set --uid 0 WRITE_SMS allow; su shell content insert --uri content://sms/inbox --bind address:s:5550100 --bind body:s:"Berlin at noon" --bind read:i:1 --bind date:l:1780000000000; content query --uri content://sms --projection body'
