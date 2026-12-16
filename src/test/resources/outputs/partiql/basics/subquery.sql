-- Scalar subquery coercion
--#[subquery-00]
1 = (SELECT "T"['b'] AS "b" FROM "default"."T" AS "T");

-- Row value subquery coercion
-- TODO: ERROR: SELECT constructor with 2 attributes cannot be coerced to a scalar. Found constructor type: struct(a: bool, b: int4, [Open(value=false), UniqueAttrs(value=true), Ordered])
-- Tracking with https://github.com/partiql/partiql-lang-kotlin/issues/1841
-- #[subquery-01]
-- (false, 1) = (SELECT "T"['a'] AS "a", "T"['b'] AS "b" FROM "default"."T" AS "T");

-- Scalar subquery coercion with aggregation
--#[subquery-02]
-- 100 = (SELECT MAX("t"['b']) FROM "default"."T" AS "t")
100 = (SELECT count(1) AS "_1" FROM "default"."T" AS "T");

-- Comparison operators with subqueries
--#[subquery-03]
SELECT "T"['a'] AS "a" FROM "default"."T" AS "T" WHERE "T"['b'] = (SELECT "T"['b'] AS "b" FROM "default"."T" AS "T" WHERE "T"['b'] = 1);

--#[subquery-04]
SELECT "T"['a'] AS "a" FROM "default"."T" AS "T" WHERE "T"['b'] > (SELECT "T"['b'] AS "b" FROM "default"."T" AS "T" WHERE "T"['b'] = 1);

--#[subquery-05]
SELECT "T"['b'] AS "b" FROM "default"."T" AS "T" WHERE "T"['b'] < (SELECT "T"['b'] AS "b" FROM "default"."T" AS "T" WHERE "T"['b'] = 1);

--#[subquery-06]
SELECT "T"['v'] AS "v" FROM "default"."T" AS "T" WHERE "T"['b'] >= (SELECT "T"['b'] AS "b" FROM "default"."T" AS "T" WHERE "T"['b'] = 1);

--#[subquery-07]
SELECT "T"['a'] AS "a" FROM "default"."T" AS "T" WHERE "T"['b'] <= (SELECT "T"['b'] AS "b" FROM "default"."T" AS "T" WHERE "T"['b'] = 1);

--#[subquery-08]
SELECT "T"['b'] AS "b" FROM "default"."T" AS "T" WHERE "T"['b'] <> (SELECT "T"['b'] AS "b" FROM "default"."T" AS "T" WHERE "T"['b'] = 1);

-- IN collection subquery
--#[subquery-09]
SELECT "T"['a'] AS "a" FROM "default"."T" AS "T" WHERE "T"['b'] IN (SELECT "T"['b'] AS "b" FROM "default"."T" AS "T" WHERE "T"['b'] > 0);

-- NOT IN subquery
--#[subquery-10]
SELECT "T"['a'] AS "a" FROM "default"."T" AS "T" WHERE "T"['b'] NOT IN (SELECT "T"['b'] AS "b" FROM "default"."T" AS "T" WHERE "T"['b'] > 0);

-- EXISTS subquery
-- TODO Exists not implemented in scribe yet. Tracking with https://github.com/partiql/partiql-scribe/issues/104
--#[subquery-11]
SELECT "T"['b'] AS "b" FROM "default"."T" AS "T" WHERE EXISTS (SELECT "t2"['v'] AS "v" FROM "default"."T" AS "t2" WHERE "t2"['b'] > 0);

-- NOT EXISTS subquery
-- TODO Exists not implemented in scribe yet. Tracking with https://github.com/partiql/partiql-scribe/issues/104
--#[subquery-12]
SELECT "T"['v'] AS "v" FROM "default"."T" AS "T" WHERE NOT (EXISTS (SELECT "t2"['a'] AS "a" FROM "default"."T" AS "t2" WHERE ("t2"['b'] > 0) AND ("t2"['b'] < 10)));

-- Nested subqueries
--#[subquery-13]
SELECT "T"['b'] AS "b" FROM "default"."T" AS "T" WHERE "T"['b'] IN (SELECT "T"['b'] AS "b" FROM "default"."T" AS "T" WHERE "T"['b'] > (SELECT "T"['b'] AS "b" FROM "default"."T" AS "T" WHERE "T"['b'] = 0));

-- Subquery in SELECT clause
--#[subquery-14]
SELECT "T"['b'] AS "b", (SELECT "t2"['v'] AS "v" FROM "default"."T" AS "t2" WHERE "t2"['b'] = 0) AS "match_v" FROM "default"."T" AS "T";

-- Multiple subqueries in WHERE
-- TODO Exists not implemented in scribe yet. Tracking with https://github.com/partiql/partiql-scribe/issues/104
-- #[subquery-15]
-- SELECT "T"['v'] AS "v" FROM "default"."T" AS "T" WHERE "T"['b'] > (SELECT "T"['b'] AS "b" FROM "default"."T" AS "T" WHERE "T"['b'] > 0) AND EXISTS (SELECT "t2"['a'] AS "a" FROM "default"."T" AS "t2" WHERE "t2"['b'] > 0);

-- Correlated subquery with aggregation
--#[subquery-16]
SELECT "t1"['a'] AS "a" FROM "default"."T" AS "t1" WHERE "t1"['b'] > (SELECT avg("t2"['b']) AS "_1" FROM "default"."T" AS "t2" WHERE "t1"['a'] = "t2"['a']);

-- Correlated IN subquery
--#[subquery-17]
SELECT "t1"['b'] AS "b" FROM "default"."T" AS "t1" WHERE "t1"['b'] IN (SELECT "t2"['b'] AS "b" FROM "default"."T" AS "t2" WHERE "t2"['a'] = "t1"['a']);

-- Correlated subquery in SELECT
--#[subquery-18]
SELECT "t1"['a'] AS "a", (SELECT max("t2"['b']) AS "_1" FROM "default"."T" AS "t2" WHERE "t2"['a'] = "t1"['a']) AS "max_b" FROM "default"."T" AS "t1";

-- Multiple correlated subqueries
--#[subquery-19]
SELECT "t1"['a'] AS "a" FROM "default"."T" AS "t1" WHERE ("t1"['b'] > (SELECT avg("t2"['b']) AS "_1" FROM "default"."T" AS "t2" WHERE "t2"['a'] = "t1"['a'])) AND ("t1"['v'] IN (SELECT "t3"['v'] AS "v" FROM "default"."T" AS "t3" WHERE "t3"['b'] = "t1"['b']));

-- Nested correlated subqueries
--#[subquery-20]
SELECT "t1"['a'] AS "a" FROM "default"."T" AS "t1" WHERE "t1"['b'] > (SELECT avg("t2"['b']) AS "_1" FROM "default"."T" AS "t2" WHERE ("t2"['a'] = "t1"['a']) AND ("t2"['b'] > (SELECT min("t3"['b']) AS "_1" FROM "default"."T" AS "t3" WHERE "t3"['a'] = "t1"['a'])));

-- Correlated with multiple references
--#[subquery-21]
SELECT "t1"['a'] AS "a" FROM "default"."T" AS "t1" WHERE (SELECT sum("t2"['b']) AS "_1" FROM "default"."T" AS "t2" WHERE ("t2"['a'] = "t1"['a']) AND ("t2"['v'] = "t1"['v'])) > CAST(10 AS BIGINT);

--#[subquery-exists-00]
SELECT "T"['b'] AS "b" FROM "default"."T" AS "T" WHERE EXISTS (SELECT 1 AS "_1" FROM "default"."T" AS "t2" WHERE "t2"['b'] = ("T"['b'] + 1));

--#[subquery-exists-01]
SELECT "T"['b'] AS "b" FROM "default"."T" AS "T" WHERE "exists"("T"['array']);

--#[subquery-fn-arg-call]
SELECT ABS((SELECT max("u"['b']) AS "_1" FROM "default"."T" AS "u")) AS "x" FROM "default"."T" AS "t";

--#[subquery-fn-arg-coalesce]
SELECT "t"['b'] AS "b" FROM "default"."T" AS "t" WHERE "t"['b'] >= COALESCE((SELECT max("u"['b']) AS "_1" FROM "default"."T" AS "u"), 0);

--#[subquery-fn-arg-nullif]
SELECT NULLIF("t"['b'], (SELECT max("u"['b']) AS "_1" FROM "default"."T" AS "u")) AS "x" FROM "default"."T" AS "t";

--#[subquery-fn-arg-aggregate]
SELECT sum((SELECT max("u"['b']) AS "_1" FROM "default"."T" AS "u")) AS "x" FROM "default"."T" AS "t";

--#[subquery-fn-arg-date-add]
SELECT DATE_ADD(DAY, (SELECT max("u"['b']) AS "_1" FROM "default"."T" AS "u"), "t"['timestamp_1']) AS "x" FROM "default"."T" AS "t";

--#[subquery-fn-arg-date-diff]
SELECT DATE_DIFF(DAY, (SELECT max("u"['timestamp_1']) AS "_1" FROM "default"."T" AS "u"), "t"['timestamp_1']) AS "x" FROM "default"."T" AS "t";

--#[subquery-fn-arg-nested]
SELECT NULLIF(COALESCE((SELECT max("u"['b']) AS "_1" FROM "default"."T" AS "u"), (SELECT min("u"['b']) AS "_1" FROM "default"."T" AS "u")), ABS((SELECT max("u"['b']) AS "_1" FROM "default"."T" AS "u"))) AS "x" FROM "default"."T" AS "t";

--#[subquery-fn-arg-exists]
SELECT COALESCE(EXISTS (SELECT 1 AS "_1" FROM "default"."T" AS "u"), false) AS "x" FROM "default"."T" AS "t";

--#[subquery-in-bag]
SELECT "t"['b'] AS "b" FROM "default"."T" AS "t" WHERE "t"['b'] IN <<(SELECT "u"['b'] AS "b" FROM "default"."T" AS "u")>>;

--#[subquery-not-in-bag]
SELECT "t"['b'] AS "b" FROM "default"."T" AS "t" WHERE "t"['b'] NOT IN <<(SELECT "u"['b'] AS "b" FROM "default"."T" AS "u")>>;

--#[subquery-in-array]
SELECT "t"['b'] AS "b" FROM "default"."T" AS "t" WHERE "t"['b'] = (SELECT "u"['b'] AS "b" FROM "default"."T" AS "u");

--#[subquery-in-bag-select-value]
SELECT "t"['b'] AS "b" FROM "default"."T" AS "t" WHERE "t"['b'] IN <<(SELECT VALUE "u"['b'] FROM "default"."T" AS "u")>>;

--#[subquery-in-bag-union]
SELECT "t"['b'] AS "b" FROM "default"."T" AS "t" WHERE "t"['b'] IN <<((SELECT "u"['b'] AS "b" FROM "default"."T" AS "u") UNION DISTINCT (SELECT "u"['b'] AS "b" FROM "default"."T" AS "u"))>>;

--#[subquery-coalesce-union]
SELECT COALESCE(((SELECT "u"['b'] AS "b" FROM "default"."T" AS "u") UNION DISTINCT (SELECT "u"['b'] AS "b" FROM "default"."T" AS "u")), 0) AS "x" FROM "default"."T" AS "t";

--#[subquery-coalesce-select-value]
SELECT COALESCE((SELECT VALUE "u"['b'] FROM "default"."T" AS "u"), 0) AS "x" FROM "default"."T" AS "t";

--#[subquery-nullif-union]
SELECT NULLIF("t"['b'], ((SELECT "u"['b'] AS "b" FROM "default"."T" AS "u") UNION DISTINCT (SELECT "u"['b'] AS "b" FROM "default"."T" AS "u"))) AS "x" FROM "default"."T" AS "t";

--#[subquery-nullif-select-value]
SELECT NULLIF("t"['b'], (SELECT VALUE "u"['b'] FROM "default"."T" AS "u")) AS "x" FROM "default"."T" AS "t";

--#[subquery-case-select-value]
SELECT CASE WHEN "t"['b'] > 0 THEN (SELECT VALUE "u"['b'] FROM "default"."T" AS "u") ELSE 0 END AS "x" FROM "default"."T" AS "t";

--#[subquery-in-left-select-value]
SELECT "t"['b'] AS "b" FROM "default"."T" AS "t" WHERE (SELECT VALUE "u"['b'] FROM "default"."T" AS "u") IN <<1, 2>>;

--#[subquery-in-left-union]
SELECT "t"['b'] AS "b" FROM "default"."T" AS "t" WHERE ((SELECT "u"['b'] AS "b" FROM "default"."T" AS "u") UNION DISTINCT (SELECT "u"['b'] AS "b" FROM "default"."T" AS "u")) IN <<1, 2>>;

--#[subquery-eq-union]
SELECT "t"['b'] AS "b" FROM "default"."T" AS "t" WHERE "t"['b'] = ((SELECT "u"['b'] AS "b" FROM "default"."T" AS "u") UNION DISTINCT (SELECT "u"['b'] AS "b" FROM "default"."T" AS "u"));

--#[subquery-in-array-select-value]
SELECT "t"['b'] AS "b" FROM "default"."T" AS "t" WHERE "t"['b'] = (SELECT VALUE "u"['b'] FROM "default"."T" AS "u");

--#[subquery-struct-select-value]
SELECT {'k': (SELECT VALUE "u"['b'] FROM "default"."T" AS "u")} AS "x" FROM "default"."T" AS "t";

--#[subquery-path-index-root-select-value]
SELECT (SELECT VALUE "u"['array'] FROM "default"."T" AS "u" ORDER BY "u"['a'] ASC NULLS LAST)[0] AS "x" FROM "default"."T" AS "t";

--#[subquery-agg-arg-select-value]
SELECT count((SELECT VALUE "u"['b'] FROM "default"."T" AS "u")) AS "c" FROM "default"."T" AS "t";




--#[subquery-fn-arg-size]
SELECT "size"((SELECT "u"['b'] AS "b" FROM "default"."T" AS "u")) AS "x" FROM "default"."T" AS "t";

--#[subquery-in-list]
SELECT "t"['b'] AS "b" FROM "default"."T" AS "t" WHERE "t"['b'] IN ((SELECT max("u"['b']) AS "_1" FROM "default"."T" AS "u"), 1);
