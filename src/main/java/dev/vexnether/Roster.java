package dev.vexnether;

import java.util.List;

/** Membros do time do Nether do Unstable SMP, com nomes exatos e kits. */
public final class Roster {
    public record Member(String name, String kit) {}

    public static final List<Member> TEAM = List.of(
            new Member("Clownpierce", "clown"),
            new Member("TorrianTheTitan", "TorrianTheTitan"),
            new Member("EmberRat", "EmberRat"),
            new Member("4blaze", "4blaze"),
            new Member("FerreMC", "FerreMC"),
            new Member("Shoebilly_", "Shoebilly_"));

    private Roster() {}
}
