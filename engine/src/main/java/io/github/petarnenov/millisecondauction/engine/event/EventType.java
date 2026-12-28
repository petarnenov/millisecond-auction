package io.github.petarnenov.millisecondauction.engine.event;

public enum EventType {
  MATCH_STARTED,
  JOB_ARRIVED,
  BID_SUBMITTED,
  DECISION_FAILED,
  CLEARING_PRICE_SET,
  BID_WON,
  BID_LOST,
  JOB_COMPLETED,
  DEADLINE_MISSED,
  THINKING_FEE_CHARGED,
  BOT_BANKRUPT,
  MATCH_ENDED
}
