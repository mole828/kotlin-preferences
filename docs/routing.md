# 界面路由与会话状态

记录日期：2026-12-07。

## 背景

单页应用常用 sealed 类型描述路由：每种界面是一个子类型，参数用领域类型表达，URL 与路由之间成对地解析和格式化，`when` 穷尽检查保证新增界面时不会漏掉分支。参考过两种写法：

| 写法 | URL | 特点 |
| --- | --- | --- |
| 极简 hash 路由 | `#/matches/HN1_12345` | 监听 `hashchange`，部署不需要任何配置 |
| History API 路由 | `/w/<workspace>/report/<task>` | 参数是领域值类，监听 `popstate`，静态服务器须把未知路径回退到 `index.html` |

曾尝试让本项目的 Web 用 `Route.Lobby` / `Route.Room(roomId)` 表示所在房间，并与 `ChatSession.join` / `leave` 双向同步。评审中发现这会把浏览器历史变成服务端业务操作，并与 `RoomState` 重复，因此撤回。本文记录路由与会话状态的分界。

## 结论

URL 表示“用户在看哪个界面”，`ChatSession.state` 表示“服务端认为用户在哪个房间”。两者只允许单向关系：

- 路由只决定渲染哪个界面、表单的初值，以及只读的加载。
- 加入、离开、发送等改变服务端状态的操作只由用户动作触发，不由 URL 变化触发。
- 房间不进入 URL，会话状态也不写回 URL。

当前 Web 登录后只有一个界面，因此不引入路由。

## 为什么房间不是路由

- **加入和离开是业务操作，不是导航**：`ChatService.join` 新增成员关系时会写入一条“加入了群聊”消息，`leave` 删除成员关系。若 `popstate` 驱动它们，后退等于退群，前进等于重新入群并再写一条入群消息；打开别人分享的房间链接，则会在点击之前就入群。
- **读取同样依赖成员关系**：消息流先检查成员关系，未加入时以 `NotInRoom` 结束。“打开房间链接即可查看消息”做不到只读，必须先 `join`。
- **`RoomState` 已是唯一来源**：它还表达了 URL 表达不了的情况：`NotJoined(removedBy)`、`busy`、被移出房间、登录失效。再用 URL 表示房间，就有两份需要同步的状态，并出现“URL 是 `Room(a)`、会话是 `NotJoined`”这类组合，正是 `RoomState` 用类型排除掉的非法状态。
- **会话不跨刷新**：登录结果只保存在内存中，刷新后 `ChatSession` 不存在，URL 中的房间无法直接恢复，仍要先登录再加入。

## 需要路由时的写法

出现可以通过链接直接打开的界面时，再按以下约定加入。下面以邀请链接为例说明形状（与 Web 的现有类型一起编译检查过，未加入仓库）：

```kotlin
sealed interface Route {
    data object Home : Route

    /** 邀请链接：只预填房间名，是否加入仍由用户决定。 */
    data class Invite(val room: RoomId) : Route
}

fun parseRoute(hash: String): Route {
    val segments = hash.removePrefix("#").trim('/').split('/')
    if (segments.size != 2 || segments[0] != "rooms") return Route.Home
    return runCatching { Route.Invite(RoomId(decodeURIComponent(segments[1]))) }
        .getOrDefault(Route.Home)
}

fun Route.toHash(): String = when (this) {
    Route.Home -> "#/"
    is Route.Invite -> "#/rooms/${encodeURIComponent(room.value)}"
}
```

`encodeURIComponent` / `decodeURIComponent` 来自 kotlin-wrappers 的 `js.uri`。界面中路由只用作初值，同样用 `when` 穷尽分支：

```kotlin
var roomName by useState {
    when (route) {
        Route.Home -> "大厅"
        is Route.Invite -> route.room.value
    }
}
```

约定：

- **参数在边界解析为领域类型**：`RoomId` 的校验在构造时完成，URL 中的非法值与非法百分号编码一并回退到默认路由，界面拿到的不会是原始字符串。不认识的路径同样回退，不报错。
- **解析与格式化成对放在一处**：`toHash` 用 `when` 穷尽，新增路由时编译器指出格式化缺少的分支；解析侧没有这种检查，应与格式化放在相邻位置一起修改。
- **路由不调用会话方法**：上例的邀请链接只预填房间名，加入仍需点击“加入房间”。路由可以触发不改变服务端状态的读取；本项目读取消息也需要成员关系，所以聊天中没有这类读取。
- **优先 hash**：部署只要求把 `/api` 转发到后端（见 [README](../README.md#构建与运行)），hash 路由不增加要求；History API 还需要静态服务器把未知路径回退到 `index.html`。
- **只有一种链接时用可空类型**：若邀请链接是唯一的路由，`parseRoute` 返回 `RoomId?` 已经足够；sealed `Route` 在出现第二种界面时才带来收益。
