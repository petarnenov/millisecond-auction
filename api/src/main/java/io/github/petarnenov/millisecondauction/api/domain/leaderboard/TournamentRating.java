package io.github.petarnenov.millisecondauction.api.domain.leaderboard;

import java.util.UUID;

/** The rounded rating of a version at the end of a tournament. */
public record TournamentRating(UUID tournamentId, long rating) {}
