/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.Test;

/**
 * Checks the contextual help registry without an Android runtime.
 *
 * <p>The enum is the single topic list: every info button and the Help page
 * read it. These tests fail the build when an id or Help row id is duplicated,
 * a resource is missing or a Help group is empty.
 */
public final class SetupHelpTest {

    @Test
    public void idsAreStableAndUnique() {
        Set<String> ids = new HashSet<>();
        for (SetupHelp topic : SetupHelp.values()) {
            assertNotNull(topic.id());
            assertFalse("blank id on " + topic, topic.id().trim().isEmpty());
            assertTrue("duplicate id " + topic.id(), ids.add(topic.id()));
        }
    }

    @Test
    public void resourcesAreNonZero() {
        for (SetupHelp topic : SetupHelp.values()) {
            assertTrue("missing title on " + topic, topic.titleRes() != 0);
            assertTrue("missing body on " + topic, topic.bodyRes() != 0);
            assertTrue("missing description on " + topic,
                    topic.contentDescriptionRes() != 0);
            assertTrue("missing Help row id on " + topic, topic.rowId() != 0);
            assertNotNull("missing group on " + topic, topic.group());
            assertTrue("missing group title on " + topic.group(),
                    topic.group().titleRes() != 0);
        }
    }

    @Test
    public void helpRowIdsAreStableAndUnique() {
        Set<Integer> rowIds = new HashSet<>();
        for (SetupHelp topic : SetupHelp.values()) {
            assertTrue("duplicate Help row id on " + topic, rowIds.add(topic.rowId()));
        }
    }

    @Test
    public void everyGroupHasAtLeastOneTopicAndNoTopicIsLost() {
        List<SetupHelp> grouped = new ArrayList<>();
        Set<SetupHelp> unique = new HashSet<>();
        for (SetupHelp.Group group : SetupHelp.Group.values()) {
            List<SetupHelp> topics = SetupHelp.forGroup(group);
            assertFalse("empty help group " + group, topics.isEmpty());
            for (SetupHelp topic : topics) {
                assertEquals(group, topic.group());
                assertTrue("topic in more than one group: " + topic, unique.add(topic));
                grouped.add(topic);
            }
        }
        assertEquals(SetupHelp.values().length, grouped.size());
        assertEquals(SetupHelp.values().length, unique.size());
    }

    @Test
    public void statusTopicLivesInTheFailureGroup() {
        assertEquals(SetupHelp.Group.IF_SOMETHING_FAILS, SetupHelp.STATUS.group());
    }
}
