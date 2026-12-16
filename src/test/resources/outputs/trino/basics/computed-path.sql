--#[computed-path-00]
SELECT element_at("T"."array", 2) AS "v" FROM "default"."T" AS "T";

--#[computed-path-01]
SELECT element_at(SPLIT("T"."c", '|'), 2) AS "v" FROM "default"."T" AS "T";

--#[computed-path-02]
SELECT element_at(CASE WHEN "T"."a" THEN "T"."array" ELSE "T"."array" END, 1) AS "v" FROM "default"."T" AS "T";

--#[computed-path-03]
SELECT element_at(COALESCE("T"."array", ARRAY[1]), 1) AS "v" FROM "default"."T" AS "T";

--#[computed-path-04]
SELECT element_at(ARRAY[1, 2, 3], 2) AS "v" FROM "default"."T" AS "T";

--#[computed-path-05]
SELECT "T"."c" FROM "default"."T" AS "T" WHERE element_at(SPLIT("T"."c", '|'), 1) = 'a';

--#[computed-path-06]
SELECT "T"."c" FROM "default"."T" AS "T" ORDER BY element_at(SPLIT("T"."c", '|'), 1) ASC NULLS LAST;

--#[computed-path-07]
SELECT element_at(SPLIT("T"."c", '|'), 1) AS "k", count(1) AS "n" FROM "default"."T" AS "T" GROUP BY element_at(SPLIT("T"."c", '|'), 1);

--#[computed-path-08]
SELECT element_at(SPLIT("T"."c", '|'), 1) AS "k" FROM "default"."T" AS "T" GROUP BY "T"."c";

--#[computed-path-09]
SELECT max(element_at(SPLIT("T"."c", '|'), 1)) AS "m" FROM "default"."T" AS "T";

--#[computed-path-10]
SELECT "t1"."b" FROM "default"."T" AS "t1" INNER JOIN "default"."T" AS "t2" ON element_at(SPLIT("t2"."c", '|'), 1) = "t1"."c";

--#[computed-path-11]
SELECT element_at(SPLIT(element_at(SPLIT("T"."c", '|'), 1), ','), 2) AS "v" FROM "default"."T" AS "T";

-- ERROR: The Trino target doesn't convert this struct constructor yet; unrelated to the index.
--#[computed-path-12]
[ScribeException{code=INVALID_PLAN}];

--#[computed-path-13]
SELECT "upper"(element_at(SPLIT("T"."c", '|'), 1)) AS "v" FROM "default"."T" AS "T";

--#[computed-path-14]
SELECT "x"."v" FROM (SELECT element_at(SPLIT("T"."c", '|'), 1) AS "v" FROM "default"."T" AS "T") AS "x";

-- ERROR: A negative index finds no element in PartiQL; after the shift to 1-based positions Trino would fail.
--#[computed-path-15]
[ScribeException{code=INVALID_PLAN}];

-- ERROR: Only an integer literal index is supported, since a negative value at run time would fail in Trino.
--#[computed-path-16]
[ScribeException{code=INVALID_PLAN}];

--#[computed-path-17]
SELECT element_at(SPLIT("t1"."c" || "t2"."c", '|'), 1) AS "v" FROM "default"."T" AS "t1" INNER JOIN "default"."T" AS "t2" ON true;

--#[computed-path-18]
SELECT "t1"."b" FROM "default"."T" AS "t1" WHERE EXISTS (SELECT 1 AS "_1" FROM "default"."T" AS "t2" WHERE element_at(SPLIT("t1"."c", '|'), 1) = "t2"."c");

--#[computed-path-19]
SELECT element_at(ARRAY[1, 2], 1) AS "v", count(1) AS "n" FROM "default"."T" AS "T";

--#[computed-path-20]
SELECT "T"."b", max(element_at(SPLIT(element_at(SPLIT("T"."c", '|'), 1), ','), 1)) AS "m" FROM "default"."T" AS "T" GROUP BY "T"."b";

--#[computed-path-21]
SELECT max(element_at(SPLIT(element_at(SPLIT("T"."c", '|'), 1), ','), 1)) AS "m" FROM "default"."T" AS "T";

--#[computed-path-22]
SELECT "T"."c" FROM "default"."T" AS "T" GROUP BY "T"."c" HAVING element_at(SPLIT("T"."c", '|'), 1) = 'a';

--#[computed-path-23]
SELECT element_at(COALESCE("t2"."array", ARRAY[1]), 1) AS "v" FROM "default"."T" AS "t1" LEFT JOIN "default"."T" AS "t2" ON "t1"."b" = "t2"."b";

--#[computed-path-24]
SELECT element_at(ARRAY[1, 2], 1) AS "v" FROM "default"."T" AS "t1" LEFT JOIN "default"."T" AS "t2" ON "t1"."b" = "t2"."b";

--#[computed-path-25]
SELECT "t1"."b" FROM "default"."T" AS "t1" LEFT JOIN "default"."T" AS "t2" ON element_at(SPLIT("t2"."c", '|'), 1) = "t1"."c";

--#[computed-path-26]
SELECT element_at(ARRAY[max("T"."b")], 1) AS "v" FROM "default"."T" AS "T";

--#[computed-path-27]
SELECT element_at(SPLIT(LAG("T"."c", 1, NULL) RESPECT NULLS OVER (ORDER BY "T"."b" ASC NULLS LAST), '|'), 1) AS "v" FROM "default"."T" AS "T";

--#[computed-path-28]
SELECT element_at(SPLIT((SELECT max("t2"."c") AS "_1" FROM "default"."T" AS "t2"), '|'), 1) AS "v" FROM "default"."T" AS "T";

--#[computed-path-29]
SELECT element_at(ARRAY["n"."field_x"], 1) AS "v" FROM "default"."EXCLUDE_T_NESTED_LIST" AS "e" CROSS JOIN UNNEST("e"."a") AS "_n"("n");
