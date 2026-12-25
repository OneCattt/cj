package com.cj.cms.controller;

import com.cj.cms.common.ApiResponse;
import com.cj.cms.dto.SaveWorkspaceBlockRequest;
import com.cj.cms.dto.WorkspaceSavedBlockResponse;
import com.cj.cms.security.AuthPrincipal;
import com.cj.cms.service.WorkspaceBlockLibraryService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 客户工作台：“我的区块”共享设计库接口（Issue #32 · Q40）。
 */
@RestController
@RequestMapping("/api/workspace/block-library")
public class WorkspaceBlockLibraryController {

    private final WorkspaceBlockLibraryService libraryService;

    public WorkspaceBlockLibraryController(WorkspaceBlockLibraryService libraryService) {
        this.libraryService = libraryService;
    }

    @GetMapping
    public ApiResponse<List<WorkspaceSavedBlockResponse>> listSavedBlocks(
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok(libraryService.listSavedBlocks(principal));
    }

    @PostMapping
    public ApiResponse<WorkspaceSavedBlockResponse> saveBlock(
            @Valid @RequestBody SaveWorkspaceBlockRequest request,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok("已保存到我的区块", libraryService.saveBlock(request, principal));
    }

    @PostMapping("/{savedBlockId}/instantiate")
    public ApiResponse<WorkspaceSavedBlockResponse> instantiate(
            @PathVariable Long savedBlockId,
            @RequestParam(name = "targetSiteId", required = false) Long targetSiteId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok(libraryService.instantiateForSite(savedBlockId, targetSiteId, principal));
    }

    @DeleteMapping("/{savedBlockId}")
    public ApiResponse<Void> deleteSavedBlock(
            @PathVariable Long savedBlockId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        libraryService.deleteSavedBlock(savedBlockId, principal);
        return ApiResponse.ok("已从我的区块删除", null);
    }
}
