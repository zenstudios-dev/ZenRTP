package com.zenstudios.zenrtp.domain;

/** Supported random coordinate sampling shapes. */
public enum RtpShape {
  /** Area-uniform disk (or annulus when {@code minRadius > 0}). */
  CIRCLE,
  /** Explicit alias for area-uniform ring between {@code minRadius} and {@code maxRadius}. */
  ANNULUS,
  /** Uniform square frame around center respecting {@code minRadius} and {@code maxRadius}. */
  SQUARE,
  /** Uniform rectangle around center using {@code maxRadius} (X) and {@code maxRadiusZ} (Z). */
  RECTANGLE
}
