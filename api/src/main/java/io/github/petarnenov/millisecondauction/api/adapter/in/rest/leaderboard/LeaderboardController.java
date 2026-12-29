package io.github.petarnenov.millisecondauction.api.adapter.in.rest.leaderboard;

import io.github.petarnenov.millisecondauction.api.application.leaderboard.ReadLeaderboard;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Get;
import io.micronaut.scheduling.TaskExecutors;
import io.micronaut.scheduling.annotation.ExecuteOn;
import java.util.List;

@Controller("/api/leaderboard")
@ExecuteOn(TaskExecutors.BLOCKING)
final class LeaderboardController {

  private final ReadLeaderboard readLeaderboard;

  LeaderboardController(ReadLeaderboard readLeaderboard) {
    this.readLeaderboard = readLeaderboard;
  }

  @Get
  List<LeaderboardEntryResponse> read() {
    return readLeaderboard.read().stream().map(LeaderboardEntryResponse::of).toList();
  }
}
