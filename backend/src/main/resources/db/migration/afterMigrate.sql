-- MIN-40 · 매 migrate 뒤 실행되는 Flyway 콜백 (여러 번 실행해도 결과가 같다).
-- 앱은 DB에 직접 접속하지 않고 Spring API만 쓴다. Supabase Data API 역할(anon·authenticated)이
-- 있으면 jinjubus 스키마 권한을 모두 회수하고, 모든 테이블에 RLS를 켠다(정책 없음 = 서버 소유 역할만 접근).
-- 이후 migration에서 테이블을 추가해도 여기서 다시 적용된다.

REVOKE ALL ON SCHEMA jinjubus FROM PUBLIC;

DO $$
DECLARE
	r text;
	t record;
BEGIN
	FOREACH r IN ARRAY ARRAY['anon', 'authenticated'] LOOP
		IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = r) THEN
			EXECUTE format('REVOKE ALL ON SCHEMA jinjubus FROM %I', r);
			EXECUTE format('REVOKE ALL ON ALL TABLES IN SCHEMA jinjubus FROM %I', r);
			EXECUTE format('REVOKE ALL ON ALL SEQUENCES IN SCHEMA jinjubus FROM %I', r);
			EXECUTE format('REVOKE ALL ON ALL FUNCTIONS IN SCHEMA jinjubus FROM %I', r);
		END IF;
	END LOOP;

	FOR t IN SELECT tablename FROM pg_tables WHERE schemaname = 'jinjubus' LOOP
		EXECUTE format('ALTER TABLE jinjubus.%I ENABLE ROW LEVEL SECURITY', t.tablename);
	END LOOP;
END
$$;
