package com.hmdp.service.impl;


import com.hmdp.dto.Result;
import com.hmdp.entity.VoucherOrder;
import com.hmdp.mapper.VoucherOrderMapper;
import com.hmdp.service.IVoucherOrderService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;

import com.hmdp.utils.RedisIdWorker;
import com.hmdp.utils.UserHolder;

import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.aop.framework.AopContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.PostConstruct;
import javax.annotation.Resource;

import java.util.Collections;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * <p>
 *  服务实现类
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
@Service
public class VoucherOrderServiceImpl extends ServiceImpl<VoucherOrderMapper, VoucherOrder> implements IVoucherOrderService {

    @Resource
    private SeckillVoucherServiceImpl seckillVoucherService;
    @Autowired
    private RedisIdWorker redisIdWorker;
    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private RedissonClient redissonClient;

    // 静态常量：加载resources/lua/check.lua脚本，返回Long类型
    private static final DefaultRedisScript<Long> SECKILL_SCRIPT;

    // 静态代码块：类加载时一次性读取lua文件
    static {
        SECKILL_SCRIPT = new DefaultRedisScript<>();
        // 路径对应 resources/lua/check.lua
        SECKILL_SCRIPT.setLocation(new ClassPathResource("lua/check.lua"));
        // 设置lua脚本返回值类型（根据你的脚本return值改，一般Long）
        SECKILL_SCRIPT.setResultType(Long.class);
    }

    //异步处理线程池
    private static  final ExecutorService SECKILL_ORDER_EXECUTOR = Executors.newSingleThreadExecutor();
    //任务阻塞队列
    private BlockingQueue<VoucherOrder> orderTasks =new ArrayBlockingQueue<>(1024 * 1024);
    //代理对象
    IVoucherOrderService proxy;

    //初始化
    @PostConstruct
    public void init(){
        SECKILL_ORDER_EXECUTOR.submit(new VoucherOrderHandler());
    }

    private class  VoucherOrderHandler  implements  Runnable{

        @Override
        public void run() {
            while(true){

                try {
                    //获取订单信息
                    VoucherOrder order = orderTasks.take();
                    //创建订单
                    handleVoucherOrder(order);
                }catch (Exception e){
                    log.error("订单处理异常"+e);
                }


            }
        }
    }

    //兜底的分布式锁，通过单线程redis中的lua脚本判断用户资格，一般情况下不会出现线程安全问题，这里设置进行兜底
    private void handleVoucherOrder(VoucherOrder order){
        //获取当前用户
        Long userId = order.getUserId();
        //获取锁
        RLock lock = redissonClient.getLock("lock:order:" + userId);
        boolean b = lock.tryLock();
        //获取锁失败 返回
        if(!b){
            log.error("不允许重复下单");
            return ;
        }
        //创建优惠券订单
        try {
            //注意：由于是spring的事务是放在threadLocal中，此时的是多线程，事务会失效
            proxy.createVoucherOrder(order);
        }finally {
            lock.unlock();
        }
    }


    @Override
    public Result seckillVoucher(Long id){
        long orderId = redisIdWorker.nextId("order");
        Long userId = UserHolder.getUser().getId();

        //执行lua脚本 判断用户资格
        Long result = stringRedisTemplate.execute(
                SECKILL_SCRIPT,
                Collections.emptyList(),
                id.toString(), userId.toString(), String.valueOf(orderId)
        );

        int r = result.intValue();
        //判断结果是否为0
        if(r!=0){
            //不为0 没有资格
            return  Result.fail(r == 1 ? "库存不足" : "不能重复下单");
        }
        VoucherOrder voucherOrder = new VoucherOrder();
        voucherOrder.setId(orderId);
        // 2.4.用户id
        voucherOrder.setUserId(userId);
        // 2.5.代金券id
        voucherOrder.setVoucherId(id);
        // 2.6.放入阻塞队列
        orderTasks.add(voucherOrder);
        //3.获取代理对象
        proxy = (IVoucherOrderService)AopContext.currentProxy();
        //4.返回订单id
        return Result.ok(orderId);
    }

    /**
     *  扣减数据库优惠券数量，新增优惠券订单
     * @param voucherOrder
     */
    @Transactional
    public void createVoucherOrder(VoucherOrder voucherOrder) {
        Long userId = voucherOrder.getUserId();
        //一人一单判断
            int count = query().eq("voucher_id", voucherOrder.getVoucherId()).eq("user_id", userId).count();
            if(count>0){
                //用户已经购买过了
                log.error("用户已经购买过了");
                return;
            }
            //5.库存充足，扣减库存
            boolean success = seckillVoucherService.update()
                    .setSql("stock = stock -1")
                    .eq("voucher_id", voucherOrder.getVoucherId())
                    .gt("stock", 0)
                    .update();  // where id = ? and stock >0
            if(!success){
                log.error("库存不足");
                return;
            }
            //新增优惠券订单记录
            save(voucherOrder);
    }
}
