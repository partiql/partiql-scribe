--#[in-00]
SELECT "T"."a" AS "a", "T"."b" AS "b", "T"."c" AS "c", "T"."d" AS "d", "T"."x" AS "x", "T"."array" AS "array", "T"."z" AS "z", "T"."v" AS "v", "T"."timestamp_1" AS "timestamp_1", "T"."timestamp_2" AS "timestamp_2" FROM "default"."T" AS "T" WHERE "T"."b" IN (1, 2);

--#[in-01]
SELECT "T"."a" AS "a", "T"."b" AS "b", "T"."c" AS "c", "T"."d" AS "d", "T"."x" AS "x", "T"."array" AS "array", "T"."z" AS "z", "T"."v" AS "v", "T"."timestamp_1" AS "timestamp_1", "T"."timestamp_2" AS "timestamp_2" FROM "default"."T" AS "T" WHERE "T"."b" IN (1, 2);

--#[in-02]
SELECT "T"."a" AS "a", "T"."b" AS "b", "T"."c" AS "c", "T"."d" AS "d", "T"."x" AS "x", "T"."array" AS "array", "T"."z" AS "z", "T"."v" AS "v", "T"."timestamp_1" AS "timestamp_1", "T"."timestamp_2" AS "timestamp_2" FROM "default"."T" AS "T" WHERE "T"."b" IN (1, 2);

--#[in-03]
SELECT "T"."a" AS "a", "T"."b" AS "b", "T"."c" AS "c", "T"."d" AS "d", "T"."x" AS "x", "T"."array" AS "array", "T"."z" AS "z", "T"."v" AS "v", "T"."timestamp_1" AS "timestamp_1", "T"."timestamp_2" AS "timestamp_2" FROM "default"."T" AS "T" WHERE "T"."b" NOT IN (1, 2);

--#[in-04]
SELECT "T"."a" AS "a", "T"."b" AS "b", "T"."c" AS "c", "T"."d" AS "d", "T"."x" AS "x", "T"."array" AS "array", "T"."z" AS "z", "T"."v" AS "v", "T"."timestamp_1" AS "timestamp_1", "T"."timestamp_2" AS "timestamp_2" FROM "default"."T" AS "T" WHERE "T"."b" NOT IN (1, 2);

--#[in-05]
SELECT "T"."a" AS "a", "T"."b" AS "b", "T"."c" AS "c", "T"."d" AS "d", "T"."x" AS "x", "T"."array" AS "array", "T"."z" AS "z", "T"."v" AS "v", "T"."timestamp_1" AS "timestamp_1", "T"."timestamp_2" AS "timestamp_2" FROM "default"."T" AS "T" WHERE "T"."b" NOT IN (1, 2);

--#[in-06]
SELECT "T"."a" AS "a", "T"."b" AS "b", "T"."c" AS "c", "T"."d" AS "d", "T"."x" AS "x", "T"."array" AS "array", "T"."z" AS "z", "T"."v" AS "v", "T"."timestamp_1" AS "timestamp_1", "T"."timestamp_2" AS "timestamp_2" FROM "default"."T" AS "T" WHERE ("T"."b", "T"."c") IN ((1, 'hello'), (2, 'world'));

--#[in-07]
SELECT "T"."a" AS "a", "T"."b" AS "b", "T"."c" AS "c", "T"."d" AS "d", "T"."x" AS "x", "T"."array" AS "array", "T"."z" AS "z", "T"."v" AS "v", "T"."timestamp_1" AS "timestamp_1", "T"."timestamp_2" AS "timestamp_2" FROM "default"."T" AS "T" WHERE ("T"."b", "T"."c") NOT IN ((1, 'hello'), (2, 'world'));


--#[in-08]
SELECT "T"."a" AS "a", "T"."b" AS "b", "T"."c" AS "c", "T"."d" AS "d", "T"."x" AS "x", "T"."array" AS "array", "T"."z" AS "z", "T"."v" AS "v", "T"."timestamp_1" AS "timestamp_1", "T"."timestamp_2" AS "timestamp_2" FROM "default"."T" AS "T" WHERE CASE WHEN contains("T"."array", "T"."b") THEN true WHEN len("T"."array") = 0 THEN false WHEN "T"."b" IS NULL OR "T"."array" IS NULL OR list_count("T"."array") < len("T"."array") THEN NULL ELSE false END;

--#[in-09]
SELECT "T"."a" AS "a", "T"."b" AS "b", "T"."c" AS "c", "T"."d" AS "d", "T"."x" AS "x", "T"."array" AS "array", "T"."z" AS "z", "T"."v" AS "v", "T"."timestamp_1" AS "timestamp_1", "T"."timestamp_2" AS "timestamp_2" FROM "default"."T" AS "T" WHERE NOT (CASE WHEN contains("T"."array", "T"."b") THEN true WHEN len("T"."array") = 0 THEN false WHEN "T"."b" IS NULL OR "T"."array" IS NULL OR list_count("T"."array") < len("T"."array") THEN NULL ELSE false END);

--#[in-10]
SELECT "T"."a" AS "a", "T"."b" AS "b", "T"."c" AS "c", "T"."d" AS "d", "T"."x" AS "x", "T"."array" AS "array", "T"."z" AS "z", "T"."v" AS "v", "T"."timestamp_1" AS "timestamp_1", "T"."timestamp_2" AS "timestamp_2" FROM "default"."T" AS "T" WHERE "T"."b" IN (SELECT "T"."b" AS "b" FROM "default"."T" AS "T");

--#[in-11]
SELECT "T"."a" AS "a", "T"."b" AS "b", "T"."c" AS "c", "T"."d" AS "d", "T"."x" AS "x", "T"."array" AS "array", "T"."z" AS "z", "T"."v" AS "v", "T"."timestamp_1" AS "timestamp_1", "T"."timestamp_2" AS "timestamp_2" FROM "default"."T" AS "T" WHERE "T"."b" NOT IN (SELECT "T"."b" AS "b" FROM "default"."T" AS "T");

--#[in-12]
SELECT "T"."b" IN (1, NULL) AS "r" FROM "default"."T" AS "T";

--#[in-13]
SELECT "T"."b" NOT IN (1, NULL) AS "r" FROM "default"."T" AS "T";

--#[in-14]
SELECT "T"."b" AS "b" FROM "default"."T" AS "T" WHERE false;

--#[in-15]
SELECT "T"."b" AS "b" FROM "default"."T" AS "T" WHERE NOT (false);

--#[in-16]
SELECT "T"."b" AS "b", NOT (false) AS "r" FROM "default"."T" AS "T";

--#[in-17]
SELECT "T"."b" AS "b", NOT (CASE WHEN contains("T"."array", CAST(NULL AS INT)) THEN true WHEN len("T"."array") = 0 THEN false WHEN CAST(NULL AS INT) IS NULL OR "T"."array" IS NULL OR list_count("T"."array") < len("T"."array") THEN NULL ELSE false END) AS "r" FROM "default"."T" AS "T";

--#[in-18]
SELECT "T"."b" AS "b", CASE WHEN contains("T"."array", "T"."b") THEN true WHEN len("T"."array") = 0 THEN false WHEN "T"."b" IS NULL OR "T"."array" IS NULL OR list_count("T"."array") < len("T"."array") THEN NULL ELSE false END AS "r" FROM "default"."T" AS "T" WHERE "T"."b" > 0;

--#[in-19]
SELECT "t1"."b" AS "b", CASE WHEN contains("t1"."array", "t1"."b") THEN true WHEN len("t1"."array") = 0 THEN false WHEN "t1"."b" IS NULL OR "t1"."array" IS NULL OR list_count("t1"."array") < len("t1"."array") THEN NULL ELSE false END AS "r", "t2"."a" AS "a" FROM "default"."T" AS "t1" INNER JOIN "default"."T" AS "t2" ON true;

--#[in-20]
SELECT CASE WHEN contains("x"."array", "x"."b") THEN true WHEN len("x"."array") = 0 THEN false WHEN "x"."b" IS NULL OR "x"."array" IS NULL OR list_count("x"."array") < len("x"."array") THEN NULL ELSE false END AS "r" FROM (SELECT "T"."a" AS "a", "T"."b" AS "b", "T"."c" AS "c", "T"."d" AS "d", "T"."x" AS "x", "T"."array" AS "array", "T"."z" AS "z", "T"."v" AS "v", "T"."timestamp_1" AS "timestamp_1", "T"."timestamp_2" AS "timestamp_2" FROM "default"."T" AS "T") AS "x";

--#[in-21]
(SELECT CASE WHEN contains("T"."array", "T"."b") THEN true WHEN len("T"."array") = 0 THEN false WHEN "T"."b" IS NULL OR "T"."array" IS NULL OR list_count("T"."array") < len("T"."array") THEN NULL ELSE false END AS "r" FROM "default"."T" AS "T") UNION ALL (SELECT CASE WHEN contains("T"."array", "T"."b") THEN true WHEN len("T"."array") = 0 THEN false WHEN "T"."b" IS NULL OR "T"."array" IS NULL OR list_count("T"."array") < len("T"."array") THEN NULL ELSE false END AS "r" FROM "default"."T" AS "T");

--#[in-22]
SELECT "T"."b" AS "b", count(1) AS "n", CASE WHEN contains("T"."array", "T"."b") THEN true WHEN len("T"."array") = 0 THEN false WHEN "T"."b" IS NULL OR "T"."array" IS NULL OR list_count("T"."array") < len("T"."array") THEN NULL ELSE false END AS "r" FROM "default"."T" AS "T" GROUP BY "T"."b", "T"."array";

--#[in-23]
SELECT "T"."b" AS "b" FROM "default"."T" AS "T" ORDER BY CASE WHEN contains("T"."array", "T"."b") THEN true WHEN len("T"."array") = 0 THEN false WHEN "T"."b" IS NULL OR "T"."array" IS NULL OR list_count("T"."array") < len("T"."array") THEN NULL ELSE false END ASC NULLS LAST;

--#[in-24]
SELECT CASE WHEN contains(COALESCE("T"."array", "T"."array"), "T"."b") THEN true WHEN len(COALESCE("T"."array", "T"."array")) = 0 THEN false WHEN "T"."b" IS NULL OR COALESCE("T"."array", "T"."array") IS NULL OR list_count(COALESCE("T"."array", "T"."array")) < len(COALESCE("T"."array", "T"."array")) THEN NULL ELSE false END AS "r" FROM "default"."T" AS "T";

--#[in-25]
SELECT CASE WHEN contains(CASE WHEN CASE WHEN contains("T"."array", "T"."b") THEN true WHEN len("T"."array") = 0 THEN false WHEN "T"."b" IS NULL OR "T"."array" IS NULL OR list_count("T"."array") < len("T"."array") THEN NULL ELSE false END THEN "T"."array" ELSE "T"."array" END, "T"."b") THEN true WHEN len(CASE WHEN CASE WHEN contains("T"."array", "T"."b") THEN true WHEN len("T"."array") = 0 THEN false WHEN "T"."b" IS NULL OR "T"."array" IS NULL OR list_count("T"."array") < len("T"."array") THEN NULL ELSE false END THEN "T"."array" ELSE "T"."array" END) = 0 THEN false WHEN "T"."b" IS NULL OR CASE WHEN CASE WHEN contains("T"."array", "T"."b") THEN true WHEN len("T"."array") = 0 THEN false WHEN "T"."b" IS NULL OR "T"."array" IS NULL OR list_count("T"."array") < len("T"."array") THEN NULL ELSE false END THEN "T"."array" ELSE "T"."array" END IS NULL OR list_count(CASE WHEN CASE WHEN contains("T"."array", "T"."b") THEN true WHEN len("T"."array") = 0 THEN false WHEN "T"."b" IS NULL OR "T"."array" IS NULL OR list_count("T"."array") < len("T"."array") THEN NULL ELSE false END THEN "T"."array" ELSE "T"."array" END) < len(CASE WHEN CASE WHEN contains("T"."array", "T"."b") THEN true WHEN len("T"."array") = 0 THEN false WHEN "T"."b" IS NULL OR "T"."array" IS NULL OR list_count("T"."array") < len("T"."array") THEN NULL ELSE false END THEN "T"."array" ELSE "T"."array" END) THEN NULL ELSE false END AS "r" FROM "default"."T" AS "T";
