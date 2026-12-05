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
        assertEquals(List.of("github", "trello_summary", "trello_boards", "trello_cards", "trello_card_changes",
                        "trello_board_changes", "trello_checklists", "trello_inbox", "trello_planner",
                        "documents", "image"),
                ChatServiceImpl.offeredGroups(EnumSet.of(Group.LOCAL, Group.CONTEXT7), true));
    }

    @Test
    void freeUserIsOfferedGithubButNotTrello() {
        assertEquals(List.of("github", "documents", "image"),
                ChatServiceImpl.offeredGroups(EnumSet.of(Group.LOCAL, Group.CONTEXT7), false));
    }

    @Test
    void attachedGroupsAreNotOfferedAgain() {
        assertEquals(List.of("trello_summary", "trello_boards", "trello_cards", "trello_card_changes", "trello_board_changes",
                        "trello_checklists", "trello_inbox", "trello_planner", "documents"),
                ChatServiceImpl.offeredGroups(EnumSet.of(Group.LOCAL, Group.GITHUB, Group.IMAGE), true));
    }

    @Test
    void everyOfferedGroupIsKnownToEnableTools() {
        assertEquals(EnableTools.GROUPS.keySet().stream().toList(),
                ChatServiceImpl.offeredGroups(EnumSet.of(Group.UPLOADED_PDF), true));
    }

    @Test
    void pdfPagesIsOfferedOnlyInAChatWithAPdf() {
        assertEquals(List.of("github", "documents", "image", "pdf_pages"),
                ChatServiceImpl.offeredGroups(EnumSet.of(Group.LOCAL, Group.CONTEXT7, Group.UPLOADED_PDF), false));
        assertEquals(List.of("github", "documents", "image"),
                ChatServiceImpl.offeredGroups(EnumSet.of(Group.LOCAL, Group.CONTEXT7), false));
    }
}
