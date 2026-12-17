package com.eventinvite.api.event;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * 同時に申し込まれても定員を超えない。本当に並べて動かすので、テスト全体をトランザクションで包まない。
 * MySQL での確かめは e2e/tests/participation.spec.ts にある
 */
@SpringBootTest
@AutoConfigureMockMvc
class ParticipationConcurrencyTest extends EventTestSupport {

    private static final int PEOPLE = 6;
    private static final int CAPACITY = 2;

    @Autowired
    private JdbcTemplate jdbc;

    private final List<String> names = new ArrayList<>();

    @AfterEach
    void cleanUp() {
        names.forEach(name -> jdbc.update("delete from users where email = ?", name + "@example.com"));
    }

    private Cookie newUser() throws Exception {
        String name = newName();
        names.add(name);
        return registerAndLogin(name);
    }

    @Test
    void simultaneousJoinsNeverExceedTheCapacity() throws Exception {
        Map<String, Object> params = venue("残りわずか");
        params.put("capacity", CAPACITY);
        Cookie host = newUser();
        List<Cookie> people = new ArrayList<>();
        for (int i = 0; i < PEOPLE; i++) {
            people.add(newUser());
        }
        ExecutorService pool = Executors.newFixedThreadPool(PEOPLE);
        try {
            for (int round = 0; round < 5; round++) {
                String id = create(host, params).get("id").asString();
                CountDownLatch ready = new CountDownLatch(1);
                List<Future<Integer>> results = new ArrayList<>();
                for (Cookie person : people) {
                    results.add(pool.submit(() -> {
                        ready.await();
                        return perform(json(post("/api/events/" + id + "/participation").cookie(person), Map.of()))
                                .getResponse().getStatus();
                    }));
                }
                ready.countDown();
                List<Integer> statuses = new ArrayList<>();
                for (Future<Integer> result : results) {
                    statuses.add(result.get());
                }
                assertEquals(CAPACITY, Collections.frequency(statuses, 200), statuses.toString());
                assertEquals(PEOPLE - CAPACITY, Collections.frequency(statuses, 409), statuses.toString());
                assertEquals(CAPACITY, jdbc.queryForObject("select count(*) from participations where event_id = ?",
                        Integer.class, id));
            }
        } finally {
            pool.shutdownNow();
        }
    }
}
