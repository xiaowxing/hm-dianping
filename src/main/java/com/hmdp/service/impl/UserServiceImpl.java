package com.hmdp.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.entity.User;
import com.hmdp.mapper.UserMapper;
import com.hmdp.service.IUserService;
import com.hmdp.utils.PasswordEncoder;
import org.springframework.stereotype.Service;

import static com.hmdp.utils.SystemConstants.DEFAULT_PASSWORD;

/**
 * <p>
 * 服务实现类
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
@Service
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements IUserService {

    @Override
    public User createUserWithPhone(String phone) {
        //新建用户
        User user = new User();
        user.setPhone(phone);
        String password = PasswordEncoder.encode(DEFAULT_PASSWORD);
        user.setPassword(password);
        boolean save = this.save(user);

        if(!save){
            throw new RuntimeException("用户创建失败，手机号：" + phone);
        }

        return user;
    }

    @Override
    public User getByPhone(String phone) {
        QueryWrapper<User> wrapper = Wrappers.query();
        wrapper.eq("phone", phone);
        return getOne(wrapper);
    }
}
