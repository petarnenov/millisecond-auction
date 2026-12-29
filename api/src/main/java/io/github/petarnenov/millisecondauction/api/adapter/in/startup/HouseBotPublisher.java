package io.github.petarnenov.millisecondauction.api.adapter.in.startup;

import io.github.petarnenov.millisecondauction.api.application.strategy.PublishHouseBots;
import io.micronaut.context.event.StartupEvent;
import io.micronaut.runtime.event.annotation.EventListener;
import jakarta.inject.Singleton;

/** Publishes the house bots while the context starts, before the server takes requests. */
@Singleton
class HouseBotPublisher {

  private final PublishHouseBots publishHouseBots;

  HouseBotPublisher(PublishHouseBots publishHouseBots) {
    this.publishHouseBots = publishHouseBots;
  }

  @EventListener
  void publish(StartupEvent event) {
    publishHouseBots.publish();
  }
}
