package com.eventinvite.api.common;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 画面の URL(/settings や /events/1 など)を直接開いたり再読み込みしたりしたときも、React の index.html を返す。
 * どの画面を出すかは React Router が URL を見て決める。/api/ と静的ファイル(/assets/...)はここに来ない
 */
@Controller
public class SpaController {

    // メールのリンク(/verify-email・/reset-password)も、ここに無いと開いたときに 404 になる
    @GetMapping({"/login", "/register", "/verify-email", "/forgot-password", "/reset-password", "/settings",
            "/events/new", "/events/{id:[0-9]+}", "/events/{id:[0-9]+}/edit", "/invite/{code}", "/me/events", "/me/events/hosting",
            "/me/events/bookmarks", "/calendar", "/notifications", "/admin/reports"})
    public String index() {
        return "forward:/index.html";
    }
}
