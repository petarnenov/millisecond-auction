package io.github.petarnenov.millisecondauction.api.adapter.in.rest.match;

import io.github.petarnenov.millisecondauction.api.application.match.FindMatch;
import io.github.petarnenov.millisecondauction.api.application.match.ReadEventLog;
import io.github.petarnenov.millisecondauction.api.application.match.StartMatch;
import io.github.petarnenov.millisecondauction.api.domain.match.InvalidMatchException;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.HttpStatus;
import io.micronaut.http.MediaType;
import io.micronaut.http.annotation.Body;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Get;
import io.micronaut.http.annotation.Post;
import io.micronaut.http.annotation.Produces;
import io.micronaut.http.annotation.QueryValue;
import io.micronaut.http.annotation.Status;
import io.micronaut.scheduling.TaskExecutors;
import io.micronaut.scheduling.annotation.ExecuteOn;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Controller("/api/matches")
@ExecuteOn(TaskExecutors.BLOCKING)
final class MatchController {

  private static final String JSON_LINES = "application/x-ndjson";

  private final StartMatch startMatch;
  private final FindMatch findMatch;
  private final ReadEventLog readEventLog;

  MatchController(StartMatch startMatch, FindMatch findMatch, ReadEventLog readEventLog) {
    this.startMatch = startMatch;
    this.findMatch = findMatch;
    this.readEventLog = readEventLog;
  }

  @Post
  @Status(HttpStatus.CREATED)
  StartedMatchResponse start(@Body StartMatchRequest request) {
    return new StartedMatchResponse(startMatch.start(request.setup()));
  }

  @Get("/{id}")
  MatchResponse find(UUID id) {
    return MatchResponse.of(findMatch.find(id));
  }

  // JSON is offered too, so that a client that accepts only JSON gets its errors and not a 406.
  @Get("/{id}/events")
  @Produces({JSON_LINES, MediaType.APPLICATION_JSON})
  HttpResponse<byte[]> events(UUID id, @QueryValue(defaultValue = "1") String from) {
    List<String> lines = readEventLog.read(id, sequenceOf(from));
    String log = lines.stream().map(line -> line + "\n").collect(Collectors.joining());
    return HttpResponse.ok(log.getBytes(StandardCharsets.UTF_8)).contentType(JSON_LINES);
  }

  private static long sequenceOf(String from) {
    try {
      return Long.parseLong(from);
    } catch (NumberFormatException invalid) {
      throw new InvalidMatchException("from is not a sequence number");
    }
  }
}
