package com.korbi.simplecurvecounter;

import android.content.Intent;
import android.os.Bundle;

import com.getcapacitor.BridgeActivity;
import com.korbi.simplecurvecounter.tracking.InboxPlugin;
import com.korbi.simplecurvecounter.tracking.RecorderPlugin;
import com.korbi.simplecurvecounter.tracking.SetupPlugin;
import com.korbi.simplecurvecounter.tracking.StorePlugin;
import com.korbi.simplecurvecounter.tracking.WidgetsPlugin;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(RecorderPlugin.class);
        registerPlugin(InboxPlugin.class);
        registerPlugin(SetupPlugin.class);
        registerPlugin(StorePlugin.class);
        registerPlugin(WidgetsPlugin.class);
        super.onCreate(savedInstanceState);
        // reopened from Recents or recreated: the old "open with" intent is replayed, don't import again
        boolean replay = savedInstanceState != null || (getIntent().getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0;
        if (!replay) {
            InboxPlugin.handle(this, getIntent());
            WidgetsPlugin.handle(getIntent());
        }
        setIntent(new Intent(Intent.ACTION_MAIN));
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        InboxPlugin.handle(this, intent);
        WidgetsPlugin.handle(intent);
        setIntent(new Intent(Intent.ACTION_MAIN));
    }
}
