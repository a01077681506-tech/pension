package com.mapdashboard.search;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 검색 "창구" 담당. 요청을 받아 서비스에 넘기고 결과를 돌려주기만 한다.
 *
 * GET /api/search?q=세종대로 110
 */
@RestController
@RequestMapping("/api")
public class SearchController {

    private final SearchService searchService;

    public SearchController(SearchService searchService) {
        this.searchService = searchService;
    }

    @GetMapping("/search")
    public List<SearchResult> search(@RequestParam("q") String query) {
        String q = query.strip();
        if (q.length() < 2) {
            return List.of();   // 한 글자 검색은 결과가 너무 많고 의미가 없어서 막는다
        }
        return searchService.search(q);
    }
}
