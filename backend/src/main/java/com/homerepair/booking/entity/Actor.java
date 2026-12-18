package com.homerepair.booking.entity;

import com.homerepair.booking.enums.ActorRole;
import com.homerepair.user.entity.User;

/** The user performing a booking action and the side they act for. */
public record Actor(User user, ActorRole role) {
  public static Actor customer(User user) {
    return new Actor(user, ActorRole.CUSTOMER);
  }

  public static Actor worker(User user) {
    return new Actor(user, ActorRole.WORKER);
  }

  public static Actor admin(User user) {
    return new Actor(user, ActorRole.ADMIN);
  }

  /** Automatic changes (no user). */
  public static Actor system() {
    return new Actor(null, ActorRole.SYSTEM);
  }
}
