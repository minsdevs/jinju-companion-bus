package io.github.minsdevs.jinjubus.common;

import java.util.OptionalLong;
import java.util.regex.Pattern;

/**
 * 앱에 내보내는 불투명 ID(stopId·routeId·routeStopId·vehicleId)와 DB bigint 사이 변환.
 * 앱은 ID를 해석하지 않으며, 서버는 형식이 맞지 않는 ID를 없는 자원으로 본다.
 */
public final class Ids {

	private static final Pattern DB_ID = Pattern.compile("^[1-9][0-9]{0,17}$");

	private Ids() {
	}

	public static String format(long id) {
		return Long.toString(id);
	}

	public static OptionalLong parse(String id) {
		return id != null && DB_ID.matcher(id).matches() ? OptionalLong.of(Long.parseLong(id)) : OptionalLong.empty();
	}

	public static long parseOrNotFound(String id) {
		return parse(id).orElseThrow(ApiException::notFound);
	}
}
