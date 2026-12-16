package com.homerepair.servicerequest.enums;

/** The customer's preferred time for the visit. */
public enum ScheduleType {
  /** As soon as possible. */
  ASAP,
  /** Some time on the day the request was published or last edited (Vietnam time). */
  TODAY,
  /** A specific date and time. */
  SPECIFIC,
  /** Any time; to be agreed with the worker. */
  FLEXIBLE
}
