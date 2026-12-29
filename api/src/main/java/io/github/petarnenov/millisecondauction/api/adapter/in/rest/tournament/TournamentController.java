package io.github.petarnenov.millisecondauction.api.adapter.in.rest.tournament;

import io.github.petarnenov.millisecondauction.api.application.tournament.FindTournament;
import io.github.petarnenov.millisecondauction.api.application.tournament.StartTournament;
import io.micronaut.http.HttpStatus;
import io.micronaut.http.annotation.Body;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Get;
import io.micronaut.http.annotation.Post;
import io.micronaut.http.annotation.Status;
import io.micronaut.scheduling.TaskExecutors;
import io.micronaut.scheduling.annotation.ExecuteOn;
import java.util.UUID;

@Controller("/api/tournaments")
@ExecuteOn(TaskExecutors.BLOCKING)
final class TournamentController {

  private final StartTournament startTournament;
  private final FindTournament findTournament;

  TournamentController(StartTournament startTournament, FindTournament findTournament) {
    this.startTournament = startTournament;
    this.findTournament = findTournament;
  }

  @Post
  @Status(HttpStatus.CREATED)
  StartedTournamentResponse start(@Body StartTournamentRequest request) {
    return new StartedTournamentResponse(startTournament.start(request.setup()));
  }

  @Get("/{id}")
  TournamentResponse find(UUID id) {
    return TournamentResponse.of(findTournament.find(id));
  }
}
