-- Scalar subquery coercion
--#[subquery-00]
1 = (SELECT b FROM T);

-- Row value subquery coercion
-- TODO: ERROR: SELECT constructor with 2 attributes cannot be coerced to a scalar. Found constructor type: struct(a: bool, b: int4, [Open(value=false), UniqueAttrs(value=true), Ordered])
-- Tracking with https://github.com/partiql/partiql-lang-kotlin/issues/1841
-- #[subquery-01]
-- (false, 1) = (SELECT a, b FROM T);

-- Scalar subquery coercion with aggregation
--#[subquery-02]
-- 100 = (SELECT MAX(t.b) FROM T as t)
100 = (SELECT COUNT(*) FROM T);

-- Comparison operators with subqueries
--#[subquery-03]
SELECT a FROM T WHERE b = (SELECT b FROM T WHERE b = 1);

--#[subquery-04]
SELECT a FROM T WHERE b > (SELECT b FROM T WHERE b = 1);

--#[subquery-05]
SELECT b FROM T WHERE b < (SELECT b FROM T WHERE b = 1);

--#[subquery-06]
SELECT v FROM T WHERE b >= (SELECT b FROM T WHERE b = 1);

--#[subquery-07]
SELECT a FROM T WHERE b <= (SELECT b FROM T WHERE b = 1);

--#[subquery-08]
SELECT b FROM T WHERE b <> (SELECT b FROM T WHERE b = 1);

-- IN collection subquery
--#[subquery-09]
SELECT a FROM T WHERE b IN (SELECT b FROM T WHERE b > 0);

-- NOT IN subquery
--#[subquery-10]
SELECT a FROM T WHERE b NOT IN (SELECT b FROM T WHERE b > 0);

-- EXISTS subquery
--#[subquery-11]
SELECT b FROM T WHERE EXISTS (SELECT v FROM T AS t2 WHERE t2.b > 0);

-- NOT EXISTS subquery
--#[subquery-12]
SELECT v FROM T WHERE NOT EXISTS (SELECT a FROM T AS t2 WHERE t2.b > 0 AND t2.b < 10);

-- Nested subqueries
--#[subquery-13]
SELECT b FROM T WHERE b IN (SELECT b FROM T WHERE b > (SELECT b FROM T WHERE b = 0));

-- Subquery in SELECT clause
--#[subquery-14]
SELECT b, (SELECT v FROM T AS t2 WHERE t2.b = 0) AS match_v FROM T;

-- Multiple subqueries in WHERE
--#[subquery-15]
SELECT v FROM T WHERE b > (SELECT b FROM T WHERE b > 0) AND EXISTS (SELECT a FROM T AS t2 WHERE t2.b > 0);

-- Correlated subquery with aggregation
--#[subquery-16]
SELECT a FROM T as t1 WHERE b > (SELECT avg(t2.b) FROM T AS t2 WHERE t1.a = t2.a);

-- Correlated IN subquery
--#[subquery-17]
SELECT b FROM T as t1 WHERE t1.b IN (SELECT t2.b FROM T AS t2 WHERE t2.a = t1.a);

-- Correlated subquery in SELECT
--#[subquery-18]
SELECT a, (SELECT MAX(t2.b) FROM T AS t2 WHERE t2.a = t1.a) AS max_b FROM T as t1;

-- Multiple correlated subqueries
--#[subquery-19]
SELECT a FROM T as t1 WHERE b > (SELECT AVG(t2.b) FROM T AS t2 WHERE t2.a = t1.a) AND v IN (SELECT t3.v FROM T AS t3 WHERE t3.b = t1.b);

-- Nested correlated subqueries
--#[subquery-20]
SELECT a FROM T as t1 WHERE b > (SELECT AVG(t2.b) FROM T AS t2 WHERE t2.a = t1.a AND t2.b > (SELECT MIN(t3.b) FROM T AS t3 WHERE t3.a = t1.a));

-- Correlated with multiple references
--#[subquery-21]
SELECT a FROM T as t1 WHERE (SELECT SUM(t2.b) FROM T AS t2 WHERE t2.a = t1.a AND t2.v = t1.v) > 10;

-- Correlated EXISTS subquery (#179)
--#[subquery-exists-00]
SELECT b FROM T WHERE EXISTS (SELECT 1 FROM T AS t2 WHERE t2.b = T.b + 1);

-- EXISTS on a collection keeps the collection-size check (#179)
--#[subquery-exists-01]
SELECT b FROM T WHERE EXISTS (T."array");

-- A subquery that is a function argument keeps its parentheses (#242).
--#[subquery-fn-arg-call]
SELECT ABS((SELECT MAX(u.b) FROM T AS u)) AS x FROM T AS t;

--#[subquery-fn-arg-coalesce]
SELECT t.b FROM T AS t WHERE t.b >= COALESCE((SELECT MAX(u.b) FROM T AS u), 0);

--#[subquery-fn-arg-nullif]
SELECT NULLIF(t.b, (SELECT MAX(u.b) FROM T AS u)) AS x FROM T AS t;

--#[subquery-fn-arg-aggregate]
SELECT SUM((SELECT MAX(u.b) FROM T AS u)) AS x FROM T AS t;

--#[subquery-fn-arg-date-add]
SELECT DATE_ADD(DAY, (SELECT MAX(u.b) FROM T AS u), t.timestamp_1) AS x FROM T AS t;

--#[subquery-fn-arg-date-diff]
SELECT DATE_DIFF(DAY, (SELECT MAX(u.timestamp_1) FROM T AS u), t.timestamp_1) AS x FROM T AS t;

--#[subquery-fn-arg-nested]
SELECT NULLIF(COALESCE((SELECT MAX(u.b) FROM T AS u), (SELECT MIN(u.b) FROM T AS u)), ABS((SELECT MAX(u.b) FROM T AS u))) AS x FROM T AS t;

--#[subquery-fn-arg-exists]
-- EXISTS keeps a single pair of parentheses as a function argument
SELECT COALESCE(EXISTS (SELECT 1 FROM T AS u), false) AS x FROM T AS t;

--#[subquery-in-bag]
-- The planner coerces a SQL SELECT in a bag element to a scalar subquery. SQL would read IN ((SELECT ...)) as a set of
-- rows, so a one-element list prints as = (SELECT ...).
SELECT t.b FROM T AS t WHERE t.b IN <<(SELECT u.b FROM T AS u)>>;

--#[subquery-not-in-bag]
-- NOT IN with one scalar subquery prints as <>
SELECT t.b FROM T AS t WHERE t.b NOT IN <<(SELECT u.b FROM T AS u)>>;

--#[subquery-in-array]
SELECT t.b FROM T AS t WHERE t.b IN [(SELECT u.b FROM T AS u)];

--#[subquery-in-bag-select-value]
-- A SELECT VALUE element stays a collection, so the SQL targets reject it
SELECT t.b FROM T AS t WHERE t.b IN <<(SELECT VALUE u.b FROM T AS u)>>;

--#[subquery-in-bag-union]
-- A set operation element stays a collection, so the SQL targets reject it
SELECT t.b FROM T AS t WHERE t.b IN <<(SELECT u.b FROM T AS u UNION SELECT u.b FROM T AS u)>>;

--#[subquery-coalesce-union]
-- A set operation argument of COALESCE stays a collection, so the SQL targets reject it
SELECT COALESCE((SELECT u.b FROM T AS u UNION SELECT u.b FROM T AS u), 0) AS x FROM T AS t;

--#[subquery-coalesce-select-value]
SELECT COALESCE((SELECT VALUE u.b FROM T AS u), 0) AS x FROM T AS t;

--#[subquery-nullif-union]
SELECT NULLIF(t.b, (SELECT u.b FROM T AS u UNION SELECT u.b FROM T AS u)) AS x FROM T AS t;

--#[subquery-nullif-select-value]
SELECT NULLIF(t.b, (SELECT VALUE u.b FROM T AS u)) AS x FROM T AS t;

--#[subquery-case-select-value]
SELECT CASE WHEN t.b > 0 THEN (SELECT VALUE u.b FROM T AS u) ELSE 0 END AS x FROM T AS t;

--#[subquery-in-left-select-value]
-- The left side of IN is a scalar position, so a collection there is rejected on the SQL targets
SELECT t.b FROM T AS t WHERE (SELECT VALUE u.b FROM T AS u) IN <<1, 2>>;

--#[subquery-in-left-union]
SELECT t.b FROM T AS t WHERE (SELECT u.b FROM T AS u UNION SELECT u.b FROM T AS u) IN <<1, 2>>;

--#[subquery-eq-union]
-- A comparison operand is a scalar position too
SELECT t.b FROM T AS t WHERE t.b = (SELECT u.b FROM T AS u UNION SELECT u.b FROM T AS u);

--#[subquery-in-array-select-value]
SELECT t.b FROM T AS t WHERE t.b IN [(SELECT VALUE u.b FROM T AS u)];

--#[subquery-struct-select-value]
SELECT {'k': (SELECT VALUE u.b FROM T AS u)} AS x FROM T AS t;

-- A collection subquery as the root of a path. ORDER BY makes the collection a list, which an index can address
--#[subquery-path-index-root-select-value]
SELECT (SELECT VALUE u."array" FROM T AS u ORDER BY u.a)[0] AS x FROM T AS t;

-- A collection subquery as an aggregate argument
--#[subquery-agg-arg-select-value]
SELECT COUNT((SELECT VALUE u.b FROM T AS u)) AS c FROM T AS t;

--#[subquery-fn-arg-size]
-- SIZE takes a collection, so its subquery argument isn't a scalar subquery. SQL would read SIZE((SELECT ...)) as a
-- scalar subquery, so the SQL targets reject it; PartiQL keeps it.
SELECT SIZE((SELECT u.b FROM T AS u)) AS x FROM T AS t;

--#[subquery-in-list]
-- A scalar subquery as an element of an IN list keeps its parentheses
SELECT t.b FROM T AS t WHERE t.b IN ((SELECT MAX(u.b) FROM T AS u), 1);
