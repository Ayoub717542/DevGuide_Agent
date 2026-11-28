package com.example.DevTutor.service.serviceImpl;

import com.example.DevTutor.tools.EnableTools;
import com.example.DevTutor.tools.ToolRouter.Group;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ChatServiceToolGroupsTest {

    @Test
    void plainTutoringOffersEveryGroup() {
        assertEquals(List.of("github", "trello_boards", "trello_cards", "trello_card_changes",
                        "trello_board_changes", "trello_checklists", "trello_inbox", "trello_planner",
                        "documents", "image"),
                ChatServiceImpl.offeredGroups(EnumSet.of(Group.LOCAL, Group.CONTEXT7)));
    }

    @Test
    void attachedGroupsAreNotOfferedAgain() {
        assertEquals(List.of("trello_boards", "trello_cards", "trello_card_changes", "trello_board_changes",
                        "trello_checklists", "trello_inbox", "trello_planner", "image"),
                ChatServiceImpl.offeredGroups(EnumSet.of(Group.LOCAL, Group.GITHUB, Group.DOCUMENTS)));
        assertEquals(List.of("github", "trello_card_changes", "trello_board_changes", "trello_checklists",
                        "trello_inbox", "trello_planner", "documents", "image"),
                ChatServiceImpl.offeredGroups(EnumSet.of(Group.LOCAL, Group.CONTEXT7, Group.TRELLO)));
        assertEquals(List.of("github", "documents", "image"),
                ChatServiceImpl.offeredGroups(EnumSet.of(Group.LOCAL, Group.TRELLO, Group.TRELLO_WRITE)));
    }

    @Test
    void everyOfferedGroupIsKnownToEnableTools() {
        assertEquals(EnableTools.GROUPS.keySet().stream().toList(),
                ChatServiceImpl.offeredGroups(EnumSet.noneOf(Group.class)));
    }
}
