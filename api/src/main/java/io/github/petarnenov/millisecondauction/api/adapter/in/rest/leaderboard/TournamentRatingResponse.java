package io.github.petarnenov.millisecondauction.api.adapter.in.rest.leaderboard;

import io.github.petarnenov.millisecondauction.api.domain.leaderboard.TournamentRating;
import io.micronaut.serde.annotation.Serdeable;
import io.micronaut.serde.annotation.SerdeableGenerated;
import java.util.UUID;

@Serdeable
// The generated serializers do not compile under -Werror.
@SerdeableGenerated(skip = true)
record TournamentRatingResponse(UUID tournamentId, long rating) {

  static TournamentRatingResponse of(TournamentRating rating) {
    return new TournamentRatingResponse(rating.tournamentId(), rating.rating());
  }
}
