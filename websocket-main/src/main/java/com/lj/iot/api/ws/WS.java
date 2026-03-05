package com.lj.iot.api.ws;

import cn.hutool.core.collection.CollectionUtil;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.lj.iot.api.ws.properties.WsProperties;
import com.lj.iot.common.base.constant.CodeConstant;
import com.lj.iot.common.base.dto.UserDto;
import com.lj.iot.common.base.vo.CommonResultVo;
import com.lj.iot.common.redis.service.ICacheService;
import io.netty.channel.*;
import io.netty.handler.codec.http.DefaultHttpResponse;
import io.netty.handler.codec.http.HttpResponse;
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;
import io.netty.handler.timeout.IdleStateEvent;
import io.netty.util.internal.PlatformDependent;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentMap;

import static io.netty.handler.codec.http.HttpVersion.HTTP_1_1;

/**
 * @author mz
 * @Date 2022/8/3
 * @since 1.0.0
 */
@Slf4j
@Component
@ChannelHandler.Sharable
public class WS extends SimpleChannelInboundHandler<TextWebSocketFrame> {

    @Autowired
    private ICacheService cacheService;
    @Autowired
    private WsProperties properties;
    // 会话TOKEN用户信息
    private static final String PRE = "_";
    private static final String SESSION_TOKEN_2_USER = PRE + "session:token:user:";


    private static final ConcurrentMap<String, Set<Channel>> user2Channel = PlatformDependent.newConcurrentHashMap();
    private static final ConcurrentMap<Channel, String> channel2User = PlatformDependent.newConcurrentHashMap();

    @Override
    public void channelActive(ChannelHandlerContext ctx) throws Exception {
        //System.out.println("与客户端建立连接，通道开启！");
        log.info("与客户端建立连接，通道开启！");
        super.channelActive(ctx);
    }

    //客户端与服务器关闭连接的时候触发，
    @Override
    public void channelInactive(ChannelHandlerContext ctx) throws Exception {
        
        String key = channel2User.get(ctx.channel());

        Optional.ofNullable(key).ifPresent(id -> {
            Set<Channel> channels = user2Channel.get(id);
            if (channels != null) {
                channels.remove(ctx.channel());
                if (channels.isEmpty()) {
                    user2Channel.remove(id);
                }
            }
            channel2User.remove(ctx.channel());
        });

        super.channelInactive(ctx);
    }

    //服务器接受客户端的数据信息，
    @Override
    protected void channelRead0(ChannelHandlerContext ctx, TextWebSocketFrame msg) {

        if ("ping".equals(msg.text())) {
            ctx.channel().writeAndFlush(new TextWebSocketFrame("pong"));
            return;
        }
        //判断用户是否加进来了
        try {

            JSONObject jsonObject = JSON.parseObject(msg.text());
            String token = jsonObject.getString("Authorization");
            String appId = jsonObject.getString("appId");

            if(StringUtils.isBlank(token)){
                //非法消息
                ctx.channel().writeAndFlush(new TextWebSocketFrame(JSON.toJSONString(CommonResultVo.INSTANCE(CodeConstant.FAILURE, "未携带鉴权信息!"))));
                return;
            }

            if(StringUtils.isNotBlank(appId)){
                UserDto userDto = cacheService.get(appId + SESSION_TOKEN_2_USER + token);
                if (userDto == null) {
                    ctx.channel().writeAndFlush(new TextWebSocketFrame(JSON.toJSONString(CommonResultVo.INSTANCE(CodeConstant.LOGIN_INFO_NOT_EXIST, "登录信息不存在，或已过期"))));
                    return;
                }
                heartBeatReply(ctx.channel(),appId,userDto.getUId());
                return;
            }

            //适配app端在心跳包里面忘记带appId的情形，后续app都适配完后可删除
            boolean find = false;
            for(String guessAppId:properties.getAppIdList()){
                //只要token不碰撞就没问题,token使用的uuid，理论上不会有碰撞的可能
                UserDto userDto = cacheService.get(guessAppId + SESSION_TOKEN_2_USER + token);
                if (userDto == null) {
                    continue;
                }
                find = true;
                heartBeatReply(ctx.channel(),guessAppId,userDto.getUId());
                break;
            }

            if(!find){
                ctx.channel().writeAndFlush(new TextWebSocketFrame(JSON.toJSONString(CommonResultVo.INSTANCE(CodeConstant.LOGIN_INFO_NOT_EXIST, "登录信息不存在，或已过期"))));
            }

        } catch (Exception e) {
            HttpResponse res = new DefaultHttpResponse(HTTP_1_1, HttpResponseStatus.BAD_REQUEST);
            ctx.channel().writeAndFlush(res).addListener(ChannelFutureListener.CLOSE);
            log.info("websocket:error={}", e);
            e.printStackTrace();
        }
    }

    private void heartBeatReply(Channel channel,String appId,String userId){
        String key = appId + userId;
        Set<Channel> channels = user2Channel.computeIfAbsent(key, k -> new HashSet<>());
        channels.add(channel);
        channel2User.put(channel, key);
        CommonResultVo<Object> resultVo = CommonResultVo.SUCCESS();
        channel.writeAndFlush(new TextWebSocketFrame(JSON.toJSONString(resultVo)));
    }

    /**
     * 心跳
     *
     * @param ctx
     * @param evt
     * @throws Exception
     */
    @Override
    public void userEventTriggered(ChannelHandlerContext ctx, Object evt) throws Exception {
        super.userEventTriggered(ctx, evt);
        //超过心跳断开连接
        if (evt == IdleStateEvent.FIRST_ALL_IDLE_STATE_EVENT) {
            ctx.channel().close();
        }
    }

    public static void send(String appId,List<String> userList, String message) {
        if(CollectionUtil.isEmpty(userList)){
            log.warn("send userList isEmpty message={}",message);
            return;
        }
        userList.forEach(userId->{send(appId,userId,message);});
    }
    /**
     *推送消息
     *
     * @param userId
     * @param message
     */
    public static void send(String appId,String userId, String message) {
        try {
            JSONObject respJson = JSONObject.parseObject(message);
            if (respJson.get("channel") != null){

                if ("TOPIC_CHANNEL_DEVICE_SCAN".equals(respJson.get("channel"))){
                    log.info("hotelSend_userId={},meessage={}", userId, message);
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
            log.info("解析出错>..{}",message);
        }
        Optional.ofNullable(user2Channel.get(appId+userId)).ifPresent(channels -> {
            for (Channel channel : channels) {
                channel.writeAndFlush(new TextWebSocketFrame(message));
            }
        });
    }

}
