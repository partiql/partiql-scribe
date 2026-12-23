--#[computed-path-00]
SELECT "T"."array"[2] AS "v" FROM "default"."T" AS "T";

--#[computed-path-01]
SELECT SPLIT("T"."c", '|')[2] AS "v" FROM "default"."T" AS "T";

--#[computed-path-02]
SELECT CASE WHEN "T"."a" THEN "T"."array" ELSE "T"."array" END[1] AS "v" FROM "default"."T" AS "T";

--#[computed-path-03]
SELECT COALESCE("T"."array", ARRAY[1])[1] AS "v" FROM "default"."T" AS "T";

--#[computed-path-04]
SELECT ARRAY[1, 2, 3][2] AS "v" FROM "default"."T" AS "T";

--#[computed-path-05]
SELECT "T"."c" AS "c" FROM "default"."T" AS "T" WHERE SPLIT("T"."c", '|')[1] = 'a';

--#[computed-path-06]
SELECT "T"."c" AS "c" FROM "default"."T" AS "T" ORDER BY SPLIT("T"."c", '|')[1] ASC NULLS LAST;

--#[computed-path-07]
SELECT SPLIT("T"."c", '|')[1] AS "k", count(1) AS "n" FROM "default"."T" AS "T" GROUP BY SPLIT("T"."c", '|')[1];

--#[computed-path-08]
SELECT SPLIT("T"."c", '|')[1] AS "k" FROM "default"."T" AS "T" GROUP BY "T"."c";

--#[computed-path-09]
SELECT max(SPLIT("T"."c", '|')[1]) AS "m" FROM "default"."T" AS "T";

--#[computed-path-10]
SELECT "t1"."b" AS "b" FROM "default"."T" AS "t1" INNER JOIN "default"."T" AS "t2" ON SPLIT("t2"."c", '|')[1] = "t1"."c";

--#[computed-path-11]
SELECT SPLIT(SPLIT("T"."c", '|')[1], ',')[2] AS "v" FROM "default"."T" AS "T";

--#[computed-path-12]
SELECT ARRAY[{'k': "T"."b"}][1]."k" AS "v" FROM "default"."T" AS "T";

--#[computed-path-13]
SELECT "upper"(SPLIT("T"."c", '|')[1]) AS "v" FROM "default"."T" AS "T";

--#[computed-path-14]
SELECT "x"."v" AS "v" FROM (SELECT SPLIT("T"."c", '|')[1] AS "v" FROM "default"."T" AS "T") AS "x";

-- ERROR: A negative index finds no element in PartiQL; DuckDB would count it from the end of the array.
--#[computed-path-15]
[ScribeException{code=INVALID_PLAN}];

-- ERROR: Only an integer literal index is supported, since DuckDB counts a negative value at run time from the end.
--#[computed-path-16]
[ScribeException{code=INVALID_PLAN}];

--#[computed-path-17]
SELECT SPLIT("t1"."c" || "t2"."c", '|')[1] AS "v" FROM "default"."T" AS "t1" INNER JOIN "default"."T" AS "t2" ON true;

--#[computed-path-18]
SELECT "t1"."b" AS "b" FROM "default"."T" AS "t1" WHERE EXISTS (SELECT 1 AS "_1" FROM "default"."T" AS "t2" WHERE SPLIT("t1"."c", '|')[1] = "t2"."c");

--#[computed-path-19]
SELECT ARRAY[1, 2][1] AS "v", count(1) AS "n" FROM "default"."T" AS "T";

--#[computed-path-20]
SELECT "T"."b" AS "b", max(SPLIT(SPLIT("T"."c", '|')[1], ',')[1]) AS "m" FROM "default"."T" AS "T" GROUP BY "T"."b";

--#[computed-path-21]
SELECT max(SPLIT(SPLIT("T"."c", '|')[1], ',')[1]) AS "m" FROM "default"."T" AS "T";

--#[computed-path-22]
SELECT "T"."c" AS "c" FROM "default"."T" AS "T" GROUP BY "T"."c" HAVING SPLIT("T"."c", '|')[1] = 'a';

--#[computed-path-23]
SELECT COALESCE("t2"."array", ARRAY[1])[1] AS "v" FROM "default"."T" AS "t1" LEFT JOIN "default"."T" AS "t2" ON "t1"."b" = "t2"."b";

--#[computed-path-24]
SELECT ARRAY[1, 2][1] AS "v" FROM "default"."T" AS "t1" LEFT JOIN "default"."T" AS "t2" ON "t1"."b" = "t2"."b";

--#[computed-path-25]
SELECT "t1"."b" AS "b" FROM "default"."T" AS "t1" LEFT JOIN "default"."T" AS "t2" ON SPLIT("t2"."c", '|')[1] = "t1"."c";

--#[computed-path-26]
SELECT ARRAY[max("T"."b")][1] AS "v" FROM "default"."T" AS "T";

--#[computed-path-27]
SELECT SPLIT(LAG("T"."c", 1, NULL) OVER (ORDER BY "T"."b" ASC NULLS LAST), '|')[1] AS "v" FROM "default"."T" AS "T";

--#[computed-path-28]
SELECT SPLIT((SELECT max("t2"."c") AS "_1" FROM "default"."T" AS "t2"), '|')[1] AS "v" FROM "default"."T" AS "T";

--#[computed-path-29]
SELECT ARRAY["n"."field_x"][1] AS "v" FROM "default"."EXCLUDE_T_NESTED_LIST" AS "e" CROSS JOIN UNNEST("e"."a") AS "_n"("n");
