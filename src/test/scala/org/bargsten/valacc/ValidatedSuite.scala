package org.bargsten.valacc

import cats.data.NonEmptyChain
import cats.data.Validated.{Invalid, Valid}
import cats.syntax.foldable.*
import org.bargsten.valacc.syntax.*

case class Pokemon(id: Int, name: String, level: Int)

class ValidatedSuite extends munit.FunSuite:

  val validPokemon: Validated[String, Pokemon] = valid(Pokemon(25, "Pikachu", 50))
  val invalidPokemon: Validated[String, Pokemon] = invalidOne("Pokemon fainted")

  // --- Valid / Invalid basics ---

  test("getOrElse returns value when valid, default when invalid"):
    assertEquals(validPokemon.getOrElse(Pokemon(0, "MissingNo", 0)), Pokemon(25, "Pikachu", 50))
    assertEquals(invalidPokemon.getOrElse(Pokemon(132, "Ditto", 10)), Pokemon(132, "Ditto", 10))

  test("isValid / isInvalid"):
    assert(validPokemon.isValid)
    assert(!validPokemon.isInvalid)
    assert(!invalidPokemon.isValid)
    assert(invalidPokemon.isInvalid)

  test("contains"):
    assert(validPokemon.contains(Pokemon(25, "Pikachu", 50)))
    assert(!validPokemon.contains(Pokemon(0, "MissingNo", 0)))
    assert(!invalidPokemon.contains(Pokemon(25, "Pikachu", 50)))

  test("exists"):
    assert(validPokemon.exists(_.level == 50))
    assert(!validPokemon.exists(_.level == 1))
    assert(!invalidPokemon.exists(_ => true))

  test("forall"):
    assert(validPokemon.forall(_.level == 50))
    assert(!validPokemon.forall(_.level == 1))
    assert(invalidPokemon.forall(_ => false))

  test("foreach"):
    var captured: Option[Pokemon] = None
    validPokemon.foreach(p => captured = Some(p))
    assertEquals(captured, Some(Pokemon(25, "Pikachu", 50)))

    var called = false
    invalidPokemon.foreach(_ => called = true)
    assert(!called)

  test("tap executes on valid only"):
    var captured: Option[Pokemon] = None
    validPokemon.tap(p => captured = Some(p))
    assertEquals(captured, Some(Pokemon(25, "Pikachu", 50)))

    var called = false
    invalidPokemon.tap(_ => called = true)
    assert(!called)

  test("tapInvalid executes on invalid only"):
    var captured: Option[NonEmptyChain[String]] = None
    invalidPokemon.tapInvalid(es => captured = Some(es))
    assertEquals(captured, Some(NonEmptyChain.one("Pokemon fainted")))

    var called = false
    validPokemon.tapInvalid(_ => called = true)
    assert(!called)

  test("orElse returns self when valid, default when invalid"):
    assertEquals(validPokemon.orElse(valid(Pokemon(151, "Mew", 50))), validPokemon)
    assertEquals(invalidPokemon.orElse(valid(Pokemon(151, "Mew", 50))), valid(Pokemon(151, "Mew", 50)))

  test("fold"):
    val res = valid(Pokemon(143, "Snorlax", 30)).fold(_ => "Error", _.name)
    assertEquals(res, "Snorlax")

    val res2 = Invalid(NonEmptyChain.of("E1", "E2")).fold(_.toList.mkString(", "), _ => "ok")
    assertEquals(res2, "E1, E2")

  test("toOption"):
    assertEquals(validPokemon.toOption, Some(Pokemon(25, "Pikachu", 50)))
    assertEquals(invalidPokemon.toOption, None)

  test("toEither"):
    assertEquals(validPokemon.toEither, Right(Pokemon(25, "Pikachu", 50)))
    assertEquals(invalidPokemon.toEither, Left(NonEmptyChain.one("Pokemon fainted")))

  // --- map / flatMap / mapErrors / recover ---

  test("map transforms valid value"):
    assertEquals(valid(Pokemon(25, "Pikachu", 50)).map(_.name), valid("Pikachu"))

  test("map on invalid returns invalid"):
    assert(invalidPokemon.map(_.name).isInvalid)

  test("flatMap chains when valid"):
    val result = validPokemon.flatMap(p => valid(Pokemon(5, "Charmeleon", p.level)))
    assertEquals(result, valid(Pokemon(5, "Charmeleon", 50)))

  test("flatMap short-circuits when invalid"):
    val result = validPokemon.flatMap { p =>
      if p.level >= 116 then valid(Pokemon(5, "Charmeleon", p.level))
      else invalidOne("Level too low to evolve")
    }
    assertEquals(result, invalidOne("Level too low to evolve"))

  test("flatMap on invalid returns invalid"):
    assert(invalidPokemon.flatMap(p => valid(p.name)).isInvalid)

  test("filterOrElse keeps valid when predicate passes"):
    assertEquals(validPokemon.filterOrElse(_.level > 10, "too low"), validPokemon)

  test("filterOrElse rejects valid when predicate fails"):
    assertEquals(validPokemon.filterOrElse(_.level > 100, "too low"), invalidOne("too low"))

  test("filterOrElse on invalid returns invalid"):
    assertEquals(invalidPokemon.filterOrElse(_ => true, "irrelevant"), invalidPokemon)

  test("mapErrors transforms errors"):
    val inv: Validated[String, Int] = Invalid(NonEmptyChain.of("low hp", "poisoned"))
    val res = inv.mapErrors(_.map(_.toUpperCase))
    assertEquals(res, Invalid(NonEmptyChain.of("LOW HP", "POISONED")))

  test("mapErrors on valid returns valid"):
    val v = valid(1)
    assertEquals(v.mapErrors(_.map(_ => 0)), v)

  test("mapEachError"):
    val inv: Validated[String, Int] = Invalid(NonEmptyChain.of("aa", "bbb"))
    assertEquals(inv.mapEachError(_.length), Invalid(NonEmptyChain.of(2, 3)))

  test("recover on invalid"):
    val inv: Validated[String, Pokemon] = Invalid(NonEmptyChain.of("E1", "E2"))
    val res = inv.recover(es => Pokemon(0, s"Recovered from ${es.size} errors", 1))
    assertEquals(res, valid(Pokemon(0, "Recovered from 2 errors", 1)))

  test("recover on valid returns valid"):
    assertEquals(validPokemon.recover(_ => Pokemon(0, "Ditto", 1)), validPokemon)

  // --- Companion ---

  test("unit returns valid unit"):
    assertEquals(Validated.unit, Valid(()))

  test("valid wraps value"):
    assertEquals(Validated.valid(42), Valid(42))

  test("invalidOne creates single-error invalid"):
    assertEquals(Validated.invalidOne("err"), Invalid(NonEmptyChain.one("err")))

  test("fromOption"):
    assertEquals(Validated.fromOption(Some(1))("missing"), valid(1))
    assertEquals(Validated.fromOption(None: Option[Int])("missing"), invalidOne("missing"))

  test("fromEither"):
    assertEquals(Validated.fromEither(Right(1)), valid(1))
    assertEquals(Validated.fromEither(Left("err")), invalidOne("err"))

  test("fromEither keeps the error type"):
    val left: Either[String, Int] = Left("err")
    val kept = Validated.fromEither(left)
    val typed: Validated[String, Int] = kept
    assertEquals(typed, invalidOne("err"))

  test("fromEither maps the error"):
    val left: Either[String, Int] = Left("err")
    val mapped: Validated[Int, Int] = Validated.fromEither(left, _.length)
    assertEquals(mapped, invalidOne(3))

  test("toValidated on Either"):
    val left: Either[String, Int] = Left("err")
    val kept: Validated[String, Int] = left.toValidated
    val mapped: Validated[Int, Int] = left.toValidated(_.length)
    assertEquals(kept, invalidOne("err"))
    assertEquals(mapped, invalidOne(3))

  test("toValidated on Try"):
    val ex = new RuntimeException("boom")
    val failed: scala.util.Try[Int] = scala.util.Failure(ex)
    val kept: Validated[Throwable, Int] = failed.toValidated
    val mapped: Validated[String, Int] = failed.toValidated(_.getMessage)
    assertEquals(kept, invalidOne(ex))
    assertEquals(mapped, invalidOne("boom"))

  test("fromTry"):
    assertEquals(Validated.fromTry(scala.util.Success(1)), valid(1))
    val ex = new RuntimeException("boom")
    assertEquals(Validated.fromTry(scala.util.Failure(ex)), invalidOne(ex))

  test("cond returns valid when true"):
    assertEquals(Validated.cond(true, 42, "err"), valid(42))

  test("cond returns invalid when false"):
    assertEquals(Validated.cond(false, 42, "err"), invalidOne("err"))

  // --- sequence ---

  test("sequence all valids"):
    val list = List(valid(1), valid(2), valid(3))
    assertEquals(list.sequence, valid(List(1, 2, 3)))

  test("sequence with invalids accumulates errors"):
    val list: List[Validated[String, Int]] = List(valid(1), invalidOne("e1"), valid(3), invalidOne("e2"))
    assertEquals(list.sequence, Invalid(NonEmptyChain.of("e1", "e2")))

  test("sequence empty list"):
    assertEquals(List.empty[Validated[String, Int]].sequence, valid(List.empty[Int]))

  // --- validateAll ---

  test("validateAll all valid returns unit"):
    assertEquals(Validated.validateAll(valid(1), valid(2), Validated.unit), Validated.unit)

  test("validateAll accumulates errors"):
    val res = Validated.validateAll(valid(1), invalidOne("e1"), Invalid(NonEmptyChain.of("e2", "e3")))
    assertEquals(res, Invalid(NonEmptyChain.of("e1", "e2", "e3")))
end ValidatedSuite
