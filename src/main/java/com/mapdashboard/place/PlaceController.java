package com.mapdashboard.place;

import com.mapdashboard.auth.LoginUser;
import com.mapdashboard.place.PlaceDtos.PlaceRequest;
import com.mapdashboard.place.PlaceDtos.PlaceResponse;
import com.mapdashboard.place.PlaceDtos.RoomRequest;
import com.mapdashboard.place.PlaceDtos.RoomResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 숙소·호실 API 창구.
 *
 *  HTTP 메서드의 뜻:  GET=조회  POST=새로 만들기  PUT=통째로 바꾸기  DELETE=삭제
 */
@RestController
@RequestMapping("/api")
public class PlaceController {

    private final PlaceService service;

    public PlaceController(PlaceService service) {
        this.service = service;
    }

    // ----- 숙소 -----

    @GetMapping("/places")
    public List<PlaceResponse> listPlaces(@AuthenticationPrincipal LoginUser me) {
        return service.listPlaces(me);
    }

    @PostMapping("/places")
    @ResponseStatus(HttpStatus.CREATED)   // 201 Created: "새로 만들어졌다"
    public PlaceResponse createPlace(@AuthenticationPrincipal LoginUser me,   // 지금 로그인한 사람 (Spring Security 가 넣어 준다)
                                     @RequestBody PlaceRequest request) {     // @RequestBody: 요청 본문의 JSON 을 객체로
        return service.createPlace(me, request);
    }

    @PutMapping("/places/{placeId}")
    public PlaceResponse renamePlace(@AuthenticationPrincipal LoginUser me,
                                     @PathVariable Long placeId,             // 주소의 {placeId} 자리의 값
                                     @RequestBody PlaceRequest request) {
        return service.renamePlace(me, placeId, request);
    }

    @DeleteMapping("/places/{placeId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)   // 204 No Content: "성공, 돌려줄 내용은 없음"
    public void deletePlace(@AuthenticationPrincipal LoginUser me, @PathVariable Long placeId) {
        service.deletePlace(me, placeId);
    }

    // ----- 호실 -----

    @GetMapping("/places/{placeId}/rooms")
    public List<RoomResponse> listRooms(@AuthenticationPrincipal LoginUser me, @PathVariable Long placeId) {
        return service.listRooms(me, placeId);
    }

    @PostMapping("/places/{placeId}/rooms")
    @ResponseStatus(HttpStatus.CREATED)
    public RoomResponse createRoom(@AuthenticationPrincipal LoginUser me, @PathVariable Long placeId,
                                   @RequestBody RoomRequest request) {
        return service.createRoom(me, placeId, request);
    }

    @PutMapping("/rooms/{roomId}")
    public RoomResponse updateRoom(@AuthenticationPrincipal LoginUser me, @PathVariable Long roomId,
                                   @RequestBody RoomRequest request) {
        return service.updateRoom(me, roomId, request);
    }

    @DeleteMapping("/rooms/{roomId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteRoom(@AuthenticationPrincipal LoginUser me, @PathVariable Long roomId) {
        service.deleteRoom(me, roomId);
    }
}
