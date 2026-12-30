package com.linkup.linkupmobile;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.linkup.linkupmobile.utils.Moderation;

import org.junit.Test;

public class ModerationTest {

    @Test
    public void ownMessagesAlwaysDeletable() {
        assertTrue(Moderation.canDelete(true, "private", null));
        assertTrue(Moderation.canDelete(true, "group", "member"));
    }

    @Test
    public void adminsAndOwnersModerateGroupsAndChannels() {
        assertTrue(Moderation.canDelete(false, "group", "admin"));
        assertTrue(Moderation.canDelete(false, "group", "owner"));
        assertTrue(Moderation.canDelete(false, "channel", "admin"));
    }

    @Test
    public void nobodyModeratesPrivateChatsOrWithoutRole() {
        assertFalse(Moderation.canDelete(false, "private", "owner"));
        assertFalse(Moderation.canDelete(false, "secret", "admin"));
        assertFalse(Moderation.canDelete(false, "group", "member"));
        assertFalse(Moderation.canDelete(false, "group", null)); // роль ще не завантажилась
    }
}
