package com.anothernop.linux.app;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

import static org.junit.Assert.assertNotNull;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class StartupLaunchTest {

    @Test
    public void launchActivity() {
        ActivityController<TermuxActivity> controller =
            Robolectric.buildActivity(TermuxActivity.class);
        controller.create().start().resume();
        TermuxActivity activity = controller.get();
        assertNotNull(activity);
        System.out.println("STARTUP_OK finishing=" + activity.isFinishing());
    }
}
